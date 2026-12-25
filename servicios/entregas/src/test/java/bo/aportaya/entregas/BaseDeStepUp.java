package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * B-20 (EJEC10) · Step-up en el SERVIDOR para autorizar una entrega (AP-CU22-13/14) y emitir su orden (AP-CU28-10/11),
 * con el ROL REAL {@code svc_entregas}, la tabla real {@code evidencia_step_up_entrega} y la validacion de produccion
 * ({@link EvidenciaDeStepUpJwt} con un {@link NimbusJwtDecoder} contra un JWKS por HTTP).
 *
 * <p>Doble declarado (regla 65): quien FIRMA la evidencia ({@link EmisorDeEvidenciaDeOperador} en lugar de identidad) y
 * {@code aportes} (recaudo). Tres niveles: correcto, limite (reuso del jti, vencida sin margen, convivencia, acto que
 * revierte) e invalido (sin evidencia, firma ajena, de otro, de otro proposito, otra audiencia, sin MFA).
 */
abstract class BaseDeStepUp extends BaseDeEntregas {

    protected static EmisorDeEvidenciaDeOperador emisor;
    protected static CU22LiquidarEntrega autorizarCU;
    protected static CU28EmitirDesembolso emitirCU;
    protected static CU22LiquidarEntrega autorizarEnConvivencia;

    @BeforeAll
    static void armarStepUp() {
        emisor = new EmisorDeEvidenciaDeOperador();
        var decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        var validador = new EvidenciaDeStepUpJwt(decodificador, EmisorDeEvidenciaDeOperador.AUD);
        var consumos = new EvidenciaStepUpRepositorio();
        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("entregas");
        var entregas = new EntregaRepositorio();
        // Fin de la convivencia ya pasado: la evidencia es obligatoria.
        var exigida = new ExigenciaDeStepUp(validador, consumos, "2020-01-01T00:00:00Z");
        autorizarCU = new CU22LiquidarEntrega(datos, entregas, outbox, Reloj.delSistema(), exigida);
        emitirCU = new CU28EmitirDesembolso(
                datos,
                new DesembolsoRepositorio(),
                entregas,
                new CuentaDestinoRepositorio(),
                new FondeoRepositorio(),
                exigida,
                new bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio(),
                outbox,
                Reloj.delSistema(),
                INTENTOS_MAXIMOS,
                Duration.ofMinutes(15),
                Duration.ofHours(24),
                // EJEC-20b (R20-01): CU-28 relee el recaudo del dueño antes de emitir; el doble de aportes (regla 65).
                aportesDoble,
                titularesDoble,
                transaccion);
        // Convivencia con su tope real (R10-04) y un reloj FIJO antes del tope: la prueba no depende de la fecha de
        // hoy.
        var convivencia = new ExigenciaDeStepUp(validador, consumos, "2026-12-15T00:00:00Z");
        autorizarEnConvivencia = new CU22LiquidarEntrega(
                datos, entregas, outbox, Reloj.fijo(java.time.Instant.parse("2026-12-10T12:00:00Z")), convivencia);
    }

    @AfterAll
    static void cerrarEmisor() {
        emisor.close();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    protected static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    protected record Fondeada(UUID entregaId, UUID cuentaId, UUID proveedorId) {}

    protected Fondeada fondeada() {
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        ContextoSesion delBeneficiario = ContextoSesion.de(
                beneficiario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco", "4055566677", "Rosa Condori", "6123456", "Rosa Condori", "6123456", "BOB"),
                delBeneficiario));
        fixtura.verificadaPorElVerificador(cuenta.cuentaId());
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuenta.cuentaId());
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
        UUID entregaId = comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        operador()))
                .entregaId();
        return new Fondeada(entregaId, cuenta.cuentaId(), fixtura.proveedor());
    }

    protected String estadoDe(UUID entregaId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", entregaId)
                .toString();
    }

    protected int consumos(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ?", entregaId);
    }

    protected void autorizarFalla(Fondeada f, ContextoSesion quien, String evidencia, String codigo) {
        assertThatThrownBy(() -> comoServicio(() -> autorizarCU.autorizar(f.entregaId(), evidencia, quien)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
        assertThat(estadoDe(f.entregaId())).isEqualTo("PROGRAMADA");
        assertThat(consumos(f.entregaId())).isZero();
    }
}
