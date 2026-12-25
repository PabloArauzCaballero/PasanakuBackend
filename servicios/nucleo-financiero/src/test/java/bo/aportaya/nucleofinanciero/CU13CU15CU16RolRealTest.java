package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CU-13, CU-15 y CU-16 · lo que una persona hace con SU billetera, por HTTP y con el rol real de la base (ADR-093, hallazgos N1 a
 * N3 de T1). Las tablas que tocan solo las ve el personal o el sistema: lo propio tiene que andar y lo ajeno se rechaza sin efecto.
 */
@DirtiesContext
class CU13CU15CU16RolRealTest extends BaseConRolReal {

    private UUID intrusa;

    @DynamicPropertySource
    static void otrosServicios(DynamicPropertyRegistry registro) {
        registro.add("URL_GRUPOS", otros::url);
        registro.add("URL_APORTES", otros::url);
        // Estas propiedades abren un contexto aparte: con las 20 conexiones de siempre, la suite entera agota la base.
        registro.add("spring.datasource.hikari.maximum-pool-size", () -> "3");
    }

    @BeforeEach
    void sinDeudasNiGrupos() {
        intrusa = fixtura.usuario();
        otros.contesta("/grupos/participaciones", 200, "[]");
        otros.contesta("/grupos/participantes/" + persona + "/actividad", 200, "{\"gruposActivos\":0}");
        otros.contesta("/grupos/participantes/" + intrusa + "/actividad", 200, "{\"gruposActivos\":0}");
    }

    private Http hacer(UUID quien, MockHttpServletRequestBuilder pedido) throws Exception {
        var r = mvc.perform(pedido.contentType("application/json")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.de(quien, "PARTICIPANTE", "BILLETERA_OPERAR", "BILLETERA_VER")))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
    }

    private Http retener(UUID quien, String monto) throws Exception {
        return hacer(
                quien,
                post("/billetera/retenciones")
                        .content(
                                """
                                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"INVERSION_VOLUNTARIA",
                                 "referenciaTipo":"ORDEN_INVERSION","referenciaId":"%s"}"""
                                        .formatted(billetera, monto, UUID.randomUUID())));
    }

    private Http cerrarRetencion(UUID quien, String retencion) throws Exception {
        return hacer(
                quien,
                post("/billetera/retenciones/{retencionId}/cierre", retencion).content("{\"desenlace\":\"LIBERADA\"}"));
    }

    private Http pedirCierre(UUID quien) throws Exception {
        return hacer(
                quien,
                post("/billetera/cierres")
                        .content(
                                """
                                {"cuentaBilleteraId":"%s","motivo":"Ya no la uso","destinoSaldo":"RETIRO"}"""
                                        .formatted(billetera)));
    }

    private Http extracto(UUID quien) throws Exception {
        LocalDate hoy = LocalDate.now(ZoneOffset.UTC);
        return hacer(
                quien,
                get("/billetera/{cuentaId}/extracto", billetera)
                        .param("desde", hoy.minusDays(30).toString())
                        .param("hasta", hoy.toString()));
    }

    private int solicitudes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.solicitud_cierre_billetera WHERE cuenta_billetera_id = ?",
                billetera);
    }

    @Test
    @DisplayName(
            "rls · CU-13 · la persona retiene su saldo y lo libera; otra persona no puede ninguna de las dos cosas")
    void retenciones() throws Exception {
        assertThat(retener(intrusa, "100.00").codigo()).isEqualTo("AP-CU13-01");
        var propia = retener(persona, "100.00");
        assertThat(propia.estado()).as(propia.crudo()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
        String retencion = propia.json().path("retencionId").asText();

        assertThat(cerrarRetencion(intrusa, retencion).estado()).isEqualTo(422);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");

        var libre = cerrarRetencion(persona, retencion);
        assertThat(libre.estado()).as(libre.crudo()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(cerrarRetencion(persona, retencion).codigo()).isEqualTo("AP-CU13-03");
    }

    @Test
    @DisplayName(
            "rls · CU-13 · la compra a un aliado aparta el saldo de la persona; ella no la puede liberar por la billetera")
    void compraAAliado() throws Exception {
        UUID publicacion = UUID.randomUUID();
        UUID socio = UUID.randomUUID();
        var destino = hacer(
                persona,
                post("/billetera/compras/destino")
                        .content("{\"publicacionId\":\"" + publicacion + "\",\"socioComercialId\":\"" + socio + "\"}"));
        String evidencia = identidad.ligada(
                "COMPRA",
                persona,
                UUID.randomUUID(),
                new LigaduraDeRetiro(
                                Proposito.COMPRA,
                                billetera,
                                UUID.fromString(destino.json()
                                        .path("destinoDeConfirmacion")
                                        .asText()),
                                EscenarioDeRetiro.bob("40.00"),
                                "compra-rol-real")
                        .huella());
        var compra = hacer(
                persona,
                post("/billetera/retenciones")
                        .content(
                                """
                                {"cuentaBilleteraId":"%s","monto":{"monto":"40.00","moneda":"BOB"},"motivo":"COMPRA_A_ALIADO",
                                 "referenciaTipo":"COMPRA_A_ALIADO","referenciaId":"%s","socioComercialId":"%s",
                                 "confirmacionDeCompra":{"publicacionId":"%s","claveDeCompra":"compra-rol-real","evidenciaMfa":"%s"}}"""
                                        .formatted(billetera, UUID.randomUUID(), socio, publicacion, evidencia)));
        assertThat(compra.estado()).as(compra.crudo()).isEqualTo(201);
        assertThat(cerrarRetencion(persona, compra.json().path("retencionId").asText())
                        .codigo())
                .isEqualTo("AP-CU13-05");
        assertThat(saldos(billetera)).isEqualTo("960.00/40.00");
    }

    @Test
    @DisplayName("rls · CU-15 · la persona saca su extracto, también con saldo retenido; el de otra se rechaza")
    void extractoPropio() throws Exception {
        assertThat(retener(persona, "100.00").estado()).isEqualTo(201);
        fixtura.cierreDelDia(billetera, LocalDate.now(ZoneOffset.UTC), new BigDecimal("900.00"), 1);

        assertThat(extracto(intrusa).codigo()).isEqualTo("AP-CU15-03");
        var propio = extracto(persona);
        assertThat(propio.estado()).as(propio.crudo()).isEqualTo(200);
        assertThat(propio.crudo()).contains("900.00");
    }

    @Test
    @DisplayName(
            "rls · CU-16 · la persona pide el cierre de su billetera y repetirlo no crea otra solicitud; otra persona no puede")
    void cierrePropio() throws Exception {
        assertThat(pedirCierre(intrusa).codigo()).isEqualTo("AP-CU16-01");
        assertThat(solicitudes()).isZero();

        var propio = pedirCierre(persona);
        assertThat(propio.estado()).as(propio.crudo()).isEqualTo(201);
        assertThat(pedirCierre(persona).json().path("solicitudId"))
                .isEqualTo(propio.json().path("solicitudId"));
        assertThat(solicitudes()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · CU-16 · con saldo retenido o un bloqueo de autoridad el cierre se frena, aunque la persona no vea esas filas")
    void cierreFrenado() throws Exception {
        assertThat(retener(persona, "100.00").estado()).isEqualTo(201);
        assertThat(pedirCierre(persona).codigo()).isEqualTo("AP-CU16-03");

        transaccion.execute(t -> bloqueoCU.ejecutar(
                new EntradaBloqueo(
                        billetera,
                        "FISCALIA",
                        "CONGELAMIENTO",
                        "OF-ROL-REAL-" + billetera,
                        Optional.of(Dinero.de("50.00", Moneda.BOB)),
                        "PARCIAL",
                        "https://of/x.pdf",
                        "b".repeat(64)),
                operadorDe(fixtura.usuario())));
        assertThat(pedirCierre(persona).codigo()).isEqualTo("AP-CU16-04");
        assertThat(solicitudes()).isZero();
    }
}
