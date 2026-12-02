package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
class CU22StepUpTest extends BaseDeEntregas {

    private static EmisorDeEvidenciaDeOperador emisor;
    private static CU22LiquidarEntrega autorizarCU;
    private static CU28EmitirDesembolso emitirCU;
    private static CU22LiquidarEntrega autorizarEnConvivencia;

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
                outbox,
                Reloj.delSistema(),
                INTENTOS_MAXIMOS,
                Duration.ofMinutes(15));
        var convivencia = new ExigenciaDeStepUp(validador, consumos, "9999-12-31T00:00:00Z");
        autorizarEnConvivencia = new CU22LiquidarEntrega(datos, entregas, outbox, Reloj.delSistema(), convivencia);
    }

    @AfterAll
    static void cerrarEmisor() {
        emisor.close();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private record Fondeada(UUID entregaId, UUID cuentaId, UUID proveedorId) {}

    private Fondeada fondeada() {
        UUID beneficiario = fixtura.usuario();
        var e = fixtura.escenario(beneficiario);
        ContextoSesion delBeneficiario = ContextoSesion.de(
                beneficiario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        var cuenta = comoServicio(() -> cuentaCU.registrar(
                new EntradaRegistro(
                        "AHORRO", "Banco", "4055566677", "Rosa Condori", "6123456", "Rosa Condori", "6123456", "BOB"),
                delBeneficiario));
        comoServicio(() -> cuentaCU.verificar(cuenta.cuentaId(), "MICRODEPOSITO", delBeneficiario));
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

    private String estadoDe(UUID entregaId) {
        return dsl.fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", entregaId)
                .toString();
    }

    private int consumos(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ?", entregaId);
    }

    private void autorizarFalla(Fondeada f, ContextoSesion quien, String evidencia, String codigo) {
        assertThatThrownBy(() -> comoServicio(() -> autorizarCU.autorizar(f.entregaId(), evidencia, quien)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
        assertThat(estadoDe(f.entregaId())).isEqualTo("PROGRAMADA");
        assertThat(consumos(f.entregaId())).isZero();
    }

    // ---- autorizar ------------------------------------------------------------------------

    @Test
    @DisplayName("CORRECTO · autorizar con evidencia valida propia: AUTORIZADA y el jti consumido una vez")
    void autorizaConEvidencia() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();

        var salida =
                comoServicio(() -> autorizarCU.autorizar(f.entregaId(), emisor.correcta(riesgos.usuarioId()), riesgos));

        assertThat(salida.estado()).isEqualTo("AUTORIZADA");
        assertThat(dsl.fetchValue(
                        "SELECT acto FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ?", f.entregaId()))
                .isEqualTo("AUTORIZAR_ENTREGA");
        assertThat(consumos(f.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("INVALIDO · sin evidencia, pasada la convivencia: AP-CU22-13 y la entrega sigue PROGRAMADA")
    void sinEvidencia() {
        Fondeada f = fondeada();
        autorizarFalla(f, operador(), null, "AP-CU22-13");
        autorizarFalla(f, operador(), "  ", "AP-CU22-13");
    }

    @Test
    @DisplayName("INVALIDO · firma ajena, de otro, de RETIRO, otra audiencia o sin MFA: AP-CU22-14 y nada cambia")
    void evidenciasInvalidas() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        UUID yo = riesgos.usuarioId();
        autorizarFalla(f, riesgos, emisor.firmaAjena(yo), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.deOtro(), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.deRetiro(yo), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.otraAudiencia(yo), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.sinMfa(yo), "AP-CU22-14");
        autorizarFalla(f, riesgos, "no-es-un-jwt", "AP-CU22-14");
    }

    @Test
    @DisplayName("LIMITE · vencida hace un segundo: AP-CU22-14 (la evidencia no tiene el margen del token de acceso)")
    void vencidaSinMargen() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        autorizarFalla(f, riesgos, emisor.vencida(riesgos.usuarioId()), "AP-CU22-14");
    }

    @Test
    @DisplayName("LIMITE · la misma evidencia en una segunda entrega: AP-CU22-14 (un solo uso)")
    void reusoDelJti() {
        Fondeada primera = fondeada();
        Fondeada segunda = fondeada();
        ContextoSesion riesgos = operador();
        String evidencia = emisor.conJti(riesgos.usuarioId(), UUID.randomUUID());
        comoServicio(() -> autorizarCU.autorizar(primera.entregaId(), evidencia, riesgos));

        autorizarFalla(segunda, riesgos, evidencia, "AP-CU22-14");
    }

    @Test
    @DisplayName("LIMITE · si el acto revierte (validacion bloqueante), la evidencia NO se gasto y sirve despues")
    void actoQueReviertNoGasta() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        String evidencia = emisor.correcta(riesgos.usuarioId());
        UUID regla = fixtura.regla("REGLA-" + UUID.randomUUID().toString().substring(0, 6), true);
        UUID validacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.validacion_pre_entrega
                    (id, entrega_id, regla_id, resultado, valor_esperado, valor_obtenido, es_bloqueante)
                VALUES (?, ?, ?, 'RECHAZADA', 'sin mora', 'con mora', true)""",
                validacion,
                f.entregaId(),
                regla);

        autorizarFalla(f, riesgos, evidencia, "AP-CU22-02");

        dslFixtura.execute(
                "UPDATE entregas.validacion_pre_entrega SET resultado = 'APROBADA' WHERE id = ?", validacion);
        assertThat(comoServicio(() -> autorizarCU.autorizar(f.entregaId(), evidencia, riesgos))
                        .estado())
                .isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("LIMITE · en convivencia, sin evidencia pasa; una evidencia presente e invalida se rechaza igual")
    void convivencia() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        assertThatThrownBy(() ->
                        comoServicio(() -> autorizarEnConvivencia.autorizar(f.entregaId(), emisor.deOtro(), riesgos)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-14"));

        assertThat(comoServicio(() -> autorizarEnConvivencia.autorizar(f.entregaId(), null, riesgos))
                        .estado())
                .isEqualTo("AUTORIZADA");
        assertThat(consumos(f.entregaId())).isZero();
    }

    // ---- emitir ---------------------------------------------------------------------------

    private Fondeada autorizada(ContextoSesion riesgos) {
        Fondeada f = fondeada();
        comoServicio(() -> autorizarCU.autorizar(f.entregaId(), emisor.correcta(riesgos.usuarioId()), riesgos));
        return f;
    }

    private EntradaOrden orden(Fondeada f, String clave, String evidencia) {
        return new EntradaOrden(f.entregaId(), f.proveedorId(), f.cuentaId(), "Turno 1", clave, false, evidencia);
    }

    private int ordenes(UUID entregaId) {
        return contar("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId);
    }

    @Test
    @DisplayName("CORRECTO · emitir con evidencia de Tesoreria: orden y jti consumido como EMITIR_DESEMBOLSO")
    void emiteConEvidencia() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        var salida = comoServicio(
                () -> emitirCU.emitir(orden(f, "su-1", emisor.correcta(tesoreria.usuarioId())), tesoreria));

        assertThat(salida.esNueva()).isTrue();
        assertThat(contar(
                        "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'EMITIR_DESEMBOLSO'",
                        f.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("INVALIDO · emitir sin evidencia: AP-CU28-10 y ninguna orden; con una de otro: AP-CU28-11")
    void emitirSinOInvalida() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();

        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(orden(f, "su-2", null), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-10"));
        assertThatThrownBy(() -> comoServicio(() -> emitirCU.emitir(orden(f, "su-3", emisor.deOtro()), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-11"));
        assertThat(ordenes(f.entregaId())).isZero();
    }

    @Test
    @DisplayName("LIMITE · reintento con la MISMA clave sin evidencia nueva: devuelve la orden, no pide otra firma")
    void reintentoIdempotenteNoPideOtraFirma() {
        Fondeada f = autorizada(operador());
        ContextoSesion tesoreria = operador();
        var primera = comoServicio(
                () -> emitirCU.emitir(orden(f, "su-4", emisor.correcta(tesoreria.usuarioId())), tesoreria));

        var segunda = comoServicio(() -> emitirCU.emitir(orden(f, "su-4", null), tesoreria));

        assertThat(segunda.ordenId()).isEqualTo(primera.ordenId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(ordenes(f.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "INVALIDO · quien autorizo no emite aunque traiga evidencia valida: AP-CU22-04 y la evidencia no se gasta")
    void segregacionAntesQueStepUp() {
        ContextoSesion riesgos = operador();
        Fondeada f = autorizada(riesgos);

        assertThatThrownBy(() -> comoServicio(
                        () -> emitirCU.emitir(orden(f, "su-5", emisor.correcta(riesgos.usuarioId())), riesgos)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-04"));
        assertThat(ordenes(f.entregaId())).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'EMITIR_DESEMBOLSO'",
                        f.entregaId()))
                .isZero();
    }
}
