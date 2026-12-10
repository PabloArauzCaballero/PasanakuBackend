package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.StepUpDeAprobacion;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EmisorDeEvidenciaDePrueba;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaDeOperadorJwt;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * B-20 (EJEC10) · La segunda firma de un retiro ({@code aprobarRetiro}) exige la evidencia step-up del APROBADOR,
 * verificada en el servidor con la validacion de produccion ({@link EvidenciaDeOperadorJwt}) y consumida en
 * {@code evidencia_mfa_consumida}, con el ROL REAL {@code svc_nucleo_financiero}.
 *
 * <p>Doble declarado (regla 65): solo quien firma la evidencia ({@link EmisorDeEvidenciaDePrueba}, en lugar de
 * identidad). {@code deOperador} emite la evidencia v2 (R10-03): {@code ADMIN} atada al acto, la orden y el monto. Su
 * {@code otroProposito} emite {@code ADMIN} SIN atadura (v1) y {@code correcto} emite {@code RETIRO}: ninguna de las dos
 * firma como operador.
 */
class CU11AprobacionStepUpTest extends BaseDeBilletera {

    private static EmisorDeEvidenciaDePrueba emisor;
    private static CU11RetirarSaldo exigida;

    @BeforeAll
    static void armarStepUp() {
        emisor = new EmisorDeEvidenciaDePrueba();
        var decodificador =
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build();
        var consumos = new EvidenciaMfaConsumidaRepositorio();
        exigida = new CU11RetirarSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRetiroRepositorio(),
                retencionCU,
                limitesCU,
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                puente,
                proveedorDeRetiro,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),
                // Fin de la convivencia ya pasado: la evidencia es obligatoria.
                new StepUpDeAprobacion(new EvidenciaDeOperadorJwt(decodificador), consumos, "2020-01-01T00:00:00Z"),
                new bo.aportaya.nucleofinanciero.infraestructura.MonitoreoDeRetirosPorMonto());
    }

    @AfterAll
    static void cerrarEmisor() {
        emisor.close();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private boolean condicionesSembradas;

    private SalidaRetiro ordenEnRevision(String clave) {
        if (!condicionesSembradas) {
            // El limite tiene exclusion por vigencia: se siembra una vez por prueba, no por orden.
            fixtura.tipoDeCambioDeHoy();
            custodia.cumpleEncaje();
            fixtura.limite("RETIRO", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
            condicionesSembradas = true;
        }
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("50000.00"));
        UUID instrumento = custodia.instrumentoDestino(usuario, true, true, null);
        SalidaRetiro salida = transaccion.execute(t -> retiroCU.solicitar(
                new EntradaRetiro(
                        clave,
                        cuenta,
                        Dinero.de("6000.00", Moneda.BOB),
                        Dinero.de("5.00", Moneda.BOB),
                        instrumento,
                        true,
                        true,
                        true),
                contextoDe(usuario)));
        assertThat(salida.estado()).isEqualTo("EN_REVISION");
        return salida;
    }

    /** La evidencia v2 correcta: aprobar (o rechazar) ESTA orden por Bs 6.000. */
    private static String firma(ContextoSesion quien, String acto, UUID orden) {
        return emisor.deOperador(
                quien.usuarioId(), UUID.randomUUID(), acto, orden, "6000.00", "BOB", EmisorDeEvidenciaDePrueba.AUD);
    }

    private String estadoDe(UUID ordenId) {
        return dsl.fetchValue("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", ordenId)
                .toString();
    }

    private void falla(UUID ordenId, ContextoSesion quien, String evidencia, String codigo) {
        assertThatThrownBy(() ->
                        comoServicio(() -> exigida.aprobar(ordenId, "clave-" + UUID.randomUUID(), evidencia, quien)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
        assertThat(estadoDe(ordenId)).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName(
            "Dado un retiro en revisión · Cuando el aprobador lo aprueba con su segundo factor de operador · Entonces queda AUTORIZADA y ese segundo factor ya no sirve otra vez")
    void apruebaConEvidencia() {
        var orden = ordenEnRevision("su-ret-1");
        ContextoSesion aprobador = operador();
        String evidencia = firma(aprobador, "APROBAR_RETIRO", orden.ordenRetiroId());

        var salida = comoServicio(() -> exigida.aprobar(orden.ordenRetiroId(), "c1", evidencia, aprobador));

        assertThat(salida.estado()).isEqualTo("AUTORIZADA");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'ADMIN'",
                        aprobador.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un retiro en revisión y vencida la convivencia del segundo factor · Cuando el aprobador lo aprueba sin segundo factor · Entonces se rechaza con AP-CU11-02 y el retiro sigue en revisión")
    void sinEvidencia() {
        var orden = ordenEnRevision("su-ret-2");
        falla(orden.ordenRetiroId(), operador(), null, "AP-CU11-02");
    }

    @Test
    @DisplayName("rls · INVALIDO · evidencia de RETIRO, de otro, firma ajena, otra audiencia o sin MFA: AP-CU11-07")
    void evidenciasInvalidas() {
        var orden = ordenEnRevision("su-ret-3");
        ContextoSesion aprobador = operador();
        UUID yo = aprobador.usuarioId();
        falla(orden.ordenRetiroId(), aprobador, emisor.correcto(yo), "AP-CU11-07"); // proposito RETIRO
        falla(orden.ordenRetiroId(), aprobador, emisor.otroSujeto(), "AP-CU11-07");
        falla(orden.ordenRetiroId(), aprobador, emisor.firmadaConOtraClave(yo), "AP-CU11-07");
        falla(orden.ordenRetiroId(), aprobador, emisor.otraAudiencia(yo), "AP-CU11-07");
        falla(orden.ordenRetiroId(), aprobador, emisor.sinAcrMfa(yo), "AP-CU11-07");
    }

    @Test
    @DisplayName("rls · LIMITE · la misma evidencia en una segunda orden: AP-CU11-07 (un solo uso)")
    void reusoDelJti() {
        var primera = ordenEnRevision("su-ret-4");
        var segunda = ordenEnRevision("su-ret-5");
        ContextoSesion aprobador = operador();
        UUID jti = UUID.randomUUID();
        String aud = EmisorDeEvidenciaDePrueba.AUD;
        comoServicio(() -> exigida.aprobar(
                primera.ordenRetiroId(),
                "c4",
                emisor.deOperador(
                        aprobador.usuarioId(), jti, "APROBAR_RETIRO", primera.ordenRetiroId(), "6000.00", "BOB", aud),
                aprobador));

        // Bien atada a la SEGUNDA orden, pero con el jti ya gastado.
        falla(
                segunda.ordenRetiroId(),
                aprobador,
                emisor.deOperador(
                        aprobador.usuarioId(), jti, "APROBAR_RETIRO", segunda.ordenRetiroId(), "6000.00", "BOB", aud),
                "AP-CU11-07");
    }

    @Test
    @DisplayName("rls · LIMITE · reintento con la MISMA clave y sin evidencia nueva: el recibo, sin pedir otra firma")
    void reintentoIdempotente() {
        var orden = ordenEnRevision("su-ret-6");
        ContextoSesion aprobador = operador();
        var primera = comoServicio(() -> exigida.aprobar(
                orden.ordenRetiroId(), "c6", firma(aprobador, "APROBAR_RETIRO", orden.ordenRetiroId()), aprobador));

        var repetida = comoServicio(() -> exigida.aprobar(orden.ordenRetiroId(), "c6", null, aprobador));

        assertThat(repetida.estado()).isEqualTo(primera.estado());
        assertThat(repetida.aprobadaPor()).isEqualTo(aprobador.usuarioId());
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · el solicitante no se aprueba aunque traiga evidencia valida: AP-CU11-10, nada se gasta")
    void autoaprobacionAntesQueNada() {
        var orden = ordenEnRevision("su-ret-7");
        UUID solicitante = dsl.fetchValue(
                                "SELECT solicitada_por FROM nucleo_financiero.orden_retiro WHERE id = ?",
                                orden.ordenRetiroId())
                        instanceof UUID u
                ? u
                : null;
        ContextoSesion elMismo = ContextoSesion.de(
                solicitante, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

        falla(orden.ordenRetiroId(), elMismo, firma(elMismo, "APROBAR_RETIRO", orden.ordenRetiroId()), "AP-CU11-10");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'ADMIN'",
                        solicitante))
                .as("el acto revirtio: la evidencia no se gasto")
                .isZero();
    }

    @Test
    @DisplayName("rls · CORRECTO · rechazar tambien es una firma: con evidencia valida, RECHAZADA")
    void rechazarConEvidencia() {
        var orden = ordenEnRevision("su-ret-8");
        ContextoSesion aprobador = operador();

        var salida = comoServicio(() -> exigida.rechazarRevision(
                orden.ordenRetiroId(),
                "destino dudoso",
                "c8",
                firma(aprobador, "RECHAZAR_RETIRO", orden.ordenRetiroId()),
                aprobador));

        assertThat(salida.estado()).isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · R10-03: evidencia de otra orden, otro monto, otro acto, sin atadura (v1) o de entregas: AP-CU11-07")
    void evidenciaAtada() {
        var orden = ordenEnRevision("su-ret-9");
        var otra = ordenEnRevision("su-ret-10");
        ContextoSesion aprobador = operador();
        UUID yo = aprobador.usuarioId();
        UUID id = orden.ordenRetiroId();
        String aud = EmisorDeEvidenciaDePrueba.AUD;
        falla(id, aprobador, firma(aprobador, "APROBAR_RETIRO", otra.ordenRetiroId()), "AP-CU11-07");
        falla(
                id,
                aprobador,
                emisor.deOperador(yo, UUID.randomUUID(), "APROBAR_RETIRO", id, "60.00", "BOB", aud),
                "AP-CU11-07");
        falla(id, aprobador, firma(aprobador, "RECHAZAR_RETIRO", id), "AP-CU11-07");
        falla(id, aprobador, emisor.otroProposito(yo), "AP-CU11-07");
        falla(
                id,
                aprobador,
                emisor.deOperador(yo, UUID.randomUUID(), "APROBAR_RETIRO", id, "6000.00", "BOB", "aportaya-entregas"),
                "AP-CU11-07");
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · H10: un PARTICIPANTE con evidencia ADMIN v2 valida no aprueba ni rechaza: AP-CU11-17")
    void soloOperador() {
        var orden = ordenEnRevision("su-ret-11");
        ContextoSesion p = ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        falla(orden.ordenRetiroId(), p, firma(p, "APROBAR_RETIRO", orden.ordenRetiroId()), "AP-CU11-17");
        assertThatThrownBy(() -> comoServicio(() -> exigida.rechazarRevision(
                        orden.ordenRetiroId(), "no", "c11", firma(p, "RECHAZAR_RETIRO", orden.ordenRetiroId()), p)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-17"));
        assertThat(estadoDe(orden.ordenRetiroId())).isEqualTo("EN_REVISION");
    }
}
