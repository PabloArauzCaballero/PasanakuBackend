package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Condicion 146 · la simulacion publica de costos, con la aplicacion entera, sin sesion y con el rol {@code svc_tarifas}. */
@SpringBootTest
@AutoConfigureMockMvc
class CU30SimulacionPublicaTest extends BaseDeTarifas {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TARIFARIO =
            "SIM-" + UUID.randomUUID().toString().substring(0, 8);

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        ArranqueTest.configuracion(registro);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_tarifas");
        registro.add("aportaya.tarifas.simulacion.tarifario", () -> TARIFARIO);
    }

    @AfterEach
    void limpiar() {
        fixtura.sinReglas(
                // Con otro codigo: cada caso arranca sin una version anterior con la cual comparar el precio
                // (R-TAR-08).
                """
                UPDATE catalogo.tarifario
                   SET estado = 'SUSTITUIDO', vigente_hasta = now(), codigo = 'P-' || left(id::text, 13)
                 WHERE codigo = ?
                """,
                TARIFARIO);
        fixtura.limpiar();
    }

    private record Respuesta(int estado, JsonNode cuerpo, String cache) {
        String total() {
            return cuerpo.path("montoTotal").path("monto").asText();
        }
    }

    /** 0,37 % sobre la recarga, con minimo 1,00 y maximo 50,00, gravada: ninguna cuenta redonda. */
    private void conTarifa() {
        conTarifa("0.0037", "1.00");
    }

    private void conTarifa(String porcentaje, String minimo) {
        UUID tarifario =
                fixtura.tarifarioVigente("V-" + UUID.randomUUID().toString().substring(0, 8));
        // Una tarifa publicada no se borra ni se edita: cada caso publica la version que sigue.
        dslFixtura.execute(
                """
                UPDATE catalogo.tarifario
                   SET version = 1 + (SELECT count(*) FROM catalogo.tarifario WHERE codigo = ?), codigo = ?
                 WHERE id = ?
                """,
                TARIFARIO,
                TARIFARIO,
                tarifario);
        UUID redondeo = fixtura.politicaDeRedondeo(
                "CENT-" + UUID.randomUUID().toString().substring(0, 8), "0.01", "BANCARIO");
        UUID hecho = dslFixtura
                .fetchOptional("SELECT id FROM tarifas.catalogo_hecho_generador WHERE codigo = 'RECARGA_ACREDITADA'")
                .map(f -> f.get("id", UUID.class))
                .orElseGet(() -> fixtura.hechoGenerador("RECARGA_ACREDITADA"));
        fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SIM",
                porcentaje,
                minimo,
                "50.00",
                true,
                true);
        if (contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'") == 0) {
            facturacion.impuesto("IVA", "0.13");
        }
        fixtura.activar(tarifario);
    }

    private Respuesta pedir(MockHttpServletRequestBuilder pedido) throws Exception {
        var r = mvc.perform(pedido).andReturn().getResponse();
        String cuerpo = r.getContentAsString();
        return new Respuesta(
                r.getStatus(),
                cuerpo.isBlank() ? JSON.createObjectNode() : JSON.readTree(cuerpo),
                r.getHeader("Cache-Control"));
    }

    private Respuesta simular(String hecho, String monto, String moneda) throws Exception {
        return pedir(get("/comisiones/costo")
                .param("hecho", hecho)
                .param("monto", monto)
                .param("moneda", moneda));
    }

    private Respuesta cotizar(String monto) throws Exception {
        return pedir(post("/comisiones/cotizaciones")
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                        """
                        {"codigoTarifario":"%s","hechoGenerador":"RECARGA_ACREDITADA","referenciaTipo":"ORDEN_RECARGA",
                         "referenciaId":"%s","montoBase":{"monto":"%s","moneda":"BOB"}}
                        """
                                .formatted(TARIFARIO, UUID.randomUUID(), monto)));
    }

    private int escrito() {
        return contar("SELECT count(*)::int FROM tarifas.cotizacion_comision")
                + contar("SELECT count(*)::int FROM tarifas.evento_dominio");
    }

    @Test
    @DisplayName(
            "cuadre · sin sesion, lo que se simula es al centavo lo que se cobra, linea por linea, y no se escribe nada")
    void loMismoQueSeCobra() throws Exception {
        conTarifa();
        for (String monto :
                new String[] {"0.01", "99.99", "270.27", "333.33", "1234.56", "13513.51", "13513.52", "999999.99"}) {
            int antes = escrito();
            var simulado = simular("RECARGA_ACREDITADA", monto, "BOB");
            assertThat(simulado.estado()).as("%s: %s", monto, simulado.cuerpo()).isEqualTo(200);
            assertThat(simulado.cache()).contains("public").contains("max-age=300");
            assertThat(escrito()).as("no guarda ni emite").isEqualTo(antes);

            var cobrado = cotizar(monto);
            assertThat(cobrado.estado()).as(cobrado.cuerpo().toString()).isEqualTo(201);
            for (String campo : new String[] {"montoComision", "montoImpuesto", "montoTotal", "desglose"}) {
                assertThat(simulado.cuerpo().path(campo))
                        .as(monto + " " + campo)
                        .isEqualTo(cobrado.cuerpo().path(campo));
            }
            assertThat(simulado.total()).isNotEqualTo("0.00");
        }
    }

    @Test
    @DisplayName(
            "cuadre · con el IVA cargado, la simulacion dice cuanto del precio es impuesto, igual que la cotizacion")
    void elImpuestoDeLoSimulado() throws Exception {
        facturacion.impuesto("IVA", "0.13");
        conTarifa();
        var simulado = simular("RECARGA_ACREDITADA", "10000.00", "BOB").cuerpo();
        // 37,00 con el impuesto adentro: 37,00 x 0,13 / 1,13.
        assertThat(simulado.path("montoTotal").path("monto").asText()).isEqualTo("37.00");
        assertThat(simulado.path("montoImpuesto").path("monto").asText()).isEqualTo("4.26");
        assertThat(simulado.path("desglose").toString()).contains("IVA").contains("Incluido en el precio");

        var cobrado = cotizar("10000.00").cuerpo();
        assertThat(simulado.path("montoImpuesto")).isEqualTo(cobrado.path("montoImpuesto"));
        assertThat(simulado.path("desglose")).isEqualTo(cobrado.path("desglose"));
    }

    @Test
    @DisplayName("rechaza · una operacion sin tarifa es un error, nunca cero; sin tarifario publicado, tambien")
    void sinTarifa() throws Exception {
        var nada = simular("RECARGA_ACREDITADA", "100.00", "BOB");
        assertThat(nada.estado()).isEqualTo(422);
        assertThat(nada.cuerpo().path("codigo").asText()).isEqualTo("AP-CU30-02");

        conTarifa();
        var falta = simular("RETIRO_EJECUTADO", "100.00", "BOB");
        assertThat(falta.estado()).isEqualTo(422);
        assertThat(falta.cuerpo().path("codigo").asText()).isEqualTo("AP-CU30-01");
    }

    @Test
    @DisplayName(
            "rechaza · lo que no es publico (el turno, vender en la tienda, el aporte), otra moneda y un importe fuera de rango: 400")
    void fueraDeLoPublico() throws Exception {
        conTarifa();
        for (String[] malo : new String[][] {
            {"ENTREGA_FONDO_ACREDITADA", "100.00", "BOB"},
            {"COMPRA_A_ALIADO", "100.00", "BOB"},
            {"APORTE_ACREDITADO", "100.00", "BOB"},
            {"INVENTADO", "100.00", "BOB"},
            {"RECARGA_ACREDITADA", "100.00", "USD"},
            {"RECARGA_ACREDITADA", "0.00", "BOB"},
            {"RECARGA_ACREDITADA", "-1.00", "BOB"},
            {"RECARGA_ACREDITADA", "1000000.00", "BOB"},
            {"RECARGA_ACREDITADA", "1e3", "BOB"}
        }) {
            assertThat(simular(malo[0], malo[1], malo[2]).estado())
                    .as(String.join(" ", malo))
                    .isEqualTo(400);
        }
    }

    /** Condicion 147: {@code valor_porcentual} es una FRACCION. Los importes son los ejemplos del contrato con la persona. */
    @ParameterizedTest(name = "{0} sobre {1} cobra {2}")
    @DisplayName("cuadre · la unidad de la tarifa: 0.0030 es 0,30 %; 0.3000 es 30 % y solo lo corta el maximo")
    @CsvSource({
        "0.0030, 2000.00, 10.00",
        "0.0030, 8000.00, 24.00",
        "0.0030, 30000.00, 50.00",
        "0.3000, 100.00, 30.00",
        "0.3000, 2000.00, 50.00",
        "0.3500, 2000.00, 50.00"
    })
    void laUnidadDeLaTarifa(String fraccion, String importe, String cobra) throws Exception {
        conTarifa(fraccion, "10.00");
        assertThat(simular("RECARGA_ACREDITADA", importe, "BOB").total()).isEqualTo(cobra);
    }
}
