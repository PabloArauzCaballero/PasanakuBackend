package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.CU16CerrarBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo;
import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * CU-16 y el cierre de una retencion (CU-13) como los pide la app: por HTTP, con {@code svc_nucleo_financiero} y la sesion de
 * la persona. Los frenos del cierre miran tablas que esa sesion no ve, y ahi «vacio» se lee «se puede»: por eso cada freno
 * exige SU mensaje. Si su consulta no ve la fila, la prueba queda en rojo.
 */
class CU16CierreConRolRealTest extends BaseConRolReal {

    @Autowired
    private CU16CerrarBilletera cierreDelServicio;

    @BeforeEach
    void sinDeudasNiGrupos() {
        otros.contesta("/grupos/participaciones", 200, "[]");
        otros.contesta("/grupos/participantes/" + persona + "/actividad", 200, "{\"gruposActivos\":0}");
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private Http pedirCierre(UUID quien) {
        return enviar(
                quien,
                post("/billetera/cierres"),
                UUID.randomUUID(),
                "{\"cuentaBilleteraId\":\"%s\",\"motivo\":\"Ya no la uso\",\"destinoSaldo\":\"RETIRO\"}"
                        .formatted(billetera));
    }

    private int solicitudes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.solicitud_cierre_billetera WHERE cuenta_billetera_id = ?",
                billetera);
    }

    private void frenaCon(String codigo, String mensaje) {
        var r = pedirCierre(persona);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
        assertThat(r.codigo()).as(r.crudo()).isEqualTo(codigo);
        assertThat(r.crudo()).contains(mensaje);
        assertThat(solicitudes()).isZero();
    }

    /** Con el dueno de la base: es la fixtura, no lo que se prueba. */
    private UUID retenido(String monto) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        EntradaRetencion.simple(billetera, bob(monto), "DISPUTA"), contextoDe(persona)))
                .retencionId();
    }

    /** La que aparta una orden de inversion: la unica que la persona suelta por su cuenta (pacto con inversiones). */
    private UUID apartadoParaInvertir(String monto) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                billetera,
                                bob(monto),
                                "INVERSION_VOLUNTARIA",
                                Optional.empty(),
                                Optional.of("ORDEN_INVERSION"),
                                Optional.of(UUID.randomUUID()),
                                Optional.empty()),
                        contextoDe(persona)))
                .retencionId();
    }

    private Http cerrarRetencion(UUID quien, UUID retencion, String desenlace) {
        return enviar(
                quien,
                post("/billetera/retenciones/{retencionId}/cierre", retencion),
                UUID.randomUUID(),
                "{\"desenlace\":\"" + desenlace + "\"}");
    }

    @Test
    @DisplayName("reintento: la persona pide el cierre de su billetera, y repetirlo devuelve la misma solicitud")
    void elTitularPuedePedirlo() {
        var primera = pedirCierre(persona);
        var segunda = pedirCierre(persona);

        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(201);
        assertThat(primera.json().path("saldoAlSolicitar").path("monto").asText())
                .isEqualTo("1000.00");
        assertThat(segunda.json().path("solicitudId")).isEqualTo(primera.json().path("solicitudId"));
        assertThat(solicitudes()).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id = ?::uuid",
                        primera.json().path("solicitudId").asText()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza el cierre con un bloqueo de autoridad vigente, y dice el numero de oficio")
    void frenaElBloqueoDeAutoridad() {
        transaccion.execute(t -> bloqueoCU.ejecutar(
                new EntradaBloqueo(
                        billetera,
                        "FISCALIA",
                        "CONGELAMIENTO",
                        "OF-FRENO-1",
                        Optional.of(bob("100.00")),
                        "PARCIAL",
                        "https://of/freno.pdf",
                        "c".repeat(64)),
                operadorDe(fixtura.usuario())));

        frenaCon("AP-CU16-04", "OF-FRENO-1");
    }

    @Test
    @DisplayName("rechaza el cierre con saldo retenido")
    void frenaElSaldoRetenido() {
        retenido("100.00");
        frenaCon("AP-CU16-03", "saldo retenido");
    }

    @Test
    @DisplayName("rechaza el cierre con un retiro en curso: esa plata esta apartada hasta que el banco responda")
    void frenaElRetiroEnCurso() {
        retiroPedido("200.00");
        frenaCon("AP-CU16-03", "saldo retenido");
    }

    @Test
    @DisplayName("rechaza cerrar la cuenta con saldo distinto de cero, aunque la solicitud ya exista")
    void frenaElSaldo() {
        UUID solicitud =
                UUID.fromString(pedirCierre(persona).json().path("solicitudId").asText());

        assertThatThrownBy(() -> cierreDelServicio.ejecutar(solicitud, operadorDe(fixtura.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Todavia queda saldo");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.cuenta_billetera WHERE id = ? AND estado = 'ACTIVA'",
                        billetera))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza pedir el cierre de una billetera ajena: ni otra persona ni alguien del backoffice")
    void nadiePideElAjeno() {
        UUID otra = fixtura.usuario();
        otros.contesta("/grupos/participantes/" + otra + "/actividad", 200, "{\"gruposActivos\":0}");

        var r = pedirCierre(otra);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
        assertThat(r.crudo()).contains("Esa billetera no existe");
        assertThatThrownBy(() -> cierreDelServicio.solicitar(
                        new CU16CerrarBilletera.EntradaCierre(billetera, "x", "RETIRO", false, false),
                        operadorDe(otra)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Esa billetera no existe");
        assertThat(solicitudes()).isZero();
    }

    @Test
    @DisplayName("cuadre: la persona suelta lo que aparto para invertir y vuelve a disponible, una sola vez")
    void elTitularLiberaSuRetencion() {
        UUID retencion = apartadoParaInvertir("300.00");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");

        var r = cerrarRetencion(persona, retencion, "LIBERADA");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        assertThat(cerrarRetencion(persona, retencion, "LIBERADA").codigo()).isEqualTo("AP-CU13-03");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("rechaza cerrar una retencion ajena, con los dos desenlaces: no cambia nada")
    void nadieCierraLaAjena() {
        UUID retencion = apartadoParaInvertir("300.00");
        UUID otra = fixtura.usuario();

        for (String desenlace : new String[] {"LIBERADA", "EJECUTADA"}) {
            assertThat(cerrarRetencion(otra, retencion, desenlace).estado())
                    .as(desenlace)
                    .isEqualTo(422);
        }
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");
    }

    @Test
    @DisplayName("rechaza que la persona suelte un embargo sobre su billetera: sigue retenido y no puede gastarlo")
    void elEmbargoNoSeSuelta() {
        UUID embargo = transaccion
                .execute(t -> bloqueoCU.ejecutar(
                        new EntradaBloqueo(
                                billetera,
                                "FISCALIA",
                                "CONGELAMIENTO",
                                "OF-SUELTA-1",
                                Optional.of(bob("400.00")),
                                "PARCIAL",
                                "https://of/suelta.pdf",
                                "d".repeat(64)),
                        operadorDe(fixtura.usuario())))
                .retencionId();

        noLaSuelta(embargo, "600.00/400.00");
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(
            value = Motivo.class,
            mode = EnumSource.Mode.EXCLUDE,
            names = {"INVERSION_VOLUNTARIA", "COMPRA_EN_MERCADO", "COMPRA_A_ALIADO"})
    @DisplayName("rechaza que la persona suelte una retencion que puso otro: antifraude, disputa y las demas")
    void loQuePusoOtroNoSeSuelta(Motivo motivo) {
        UUID retencion = transaccion
                .execute(t -> retencionCU.retener(
                        EntradaRetencion.simple(billetera, bob("400.00"), motivo.name()), contextoDe(persona)))
                .retencionId();

        noLaSuelta(retencion, "600.00/400.00");
    }

    @Test
    @DisplayName("rechaza que la persona de por ejecutada su inversion: eso lo hace inversiones, con el debito")
    void laInversionNoLaEjecutaLaPersona() {
        UUID retencion = apartadoParaInvertir("300.00");
        assertThat(cerrarRetencion(persona, retencion, "EJECUTADA").codigo()).isEqualTo("AP-CU13-05");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");
    }

    private void noLaSuelta(UUID retencion, String saldosEsperados) {
        for (String desenlace : new String[] {"LIBERADA", "EJECUTADA"}) {
            var r = cerrarRetencion(persona, retencion, desenlace);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
            assertThat(r.codigo()).as(r.crudo()).isEqualTo("AP-CU13-05");
            // No se le cuenta por que esta retenido.
            assertThat(r.crudo()).doesNotContain("ANTIFRAUDE", "ORDEN_AUTORIDAD", "FISCALIA");
            assertThat(saldos(billetera)).as(desenlace).isEqualTo(saldosEsperados);
        }
    }

    @Test
    @DisplayName("rechaza que la persona suelte la plata de su propio retiro en curso (R-BIL-38)")
    void elRetiroEnCursoNoSeSuelta() {
        UUID orden = retiroPedido("200.00");
        UUID retencion = dslFixtura
                .fetchOne("SELECT retencion_id FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, UUID.class);
        String antes = saldos(billetera);

        for (String desenlace : new String[] {"LIBERADA", "EJECUTADA"}) {
            assertThat(cerrarRetencion(persona, retencion, desenlace).estado())
                    .as(desenlace)
                    .isEqualTo(422);
        }
        assertThat(saldos(billetera)).isEqualTo(antes);
    }
}
