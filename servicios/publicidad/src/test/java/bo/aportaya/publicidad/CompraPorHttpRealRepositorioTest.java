package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-139 por HTTP de verdad: la confirmacion autoriza la compra, no la identifica. Quien cierra la app sin ver la
 * respuesta y vuelve a confirmar trae otra evidencia, y tiene que encontrar su compra. Nucleo es el doble de su contrato.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({HttpReal.class, CompraPorHttpRealRepositorioTest.Dobles.class})
class CompraPorHttpRealRepositorioTest extends BaseDeCompras {

    private static final DobleDeNucleo NUCLEO = new DobleDeNucleo();
    private static final ObjectMapper JSON = new ObjectMapper();

    @TestConfiguration
    static class Dobles {
        @Bean
        @Primary
        BilleteraDeCompras nucleoDePrueba() {
            return NUCLEO;
        }
    }

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        registro.add("SOCIOS_KYB_NIVEL_KYC_MINIMO", () -> "BASICO");
        HttpReal.configurar(registro);
    }

    @LocalServerPort
    int puerto;

    @Test
    @DisplayName(
            "reintento por HTTP real con otra confirmación, o sin ella: la misma compra, una retención y una unidad")
    void otraConfirmacion() throws Exception {
        String clave = UUID.randomUUID().toString();
        int antes = NUCLEO.retenciones.size();
        var primera = comprarPorHttp(comprador, clave, oferta, "120.00", null, "confirmacion-1");
        assertThat(primera.statusCode()).as(primera.body()).isEqualTo(201);
        for (String otra : new String[] {"confirmacion-2", null}) {
            var repetida = comprarPorHttp(comprador, clave, oferta, "120.00", null, otra);
            assertThat(repetida.statusCode()).as(repetida.body()).isBetween(200, 201);
            assertThat(JSON.readTree(repetida.body())).isEqualTo(JSON.readTree(primera.body()));
        }
        assertThat(NUCLEO.retenciones).hasSize(antes + 1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza la misma clave si cambia lo que se compra: importe, producto, sucursal o persona, y no aparta nada")
    void otroPedido() throws Exception {
        String clave = UUID.randomUUID().toString();
        assertThat(comprarPorHttp(comprador, clave, oferta, "120.00", null, "c-1")
                        .statusCode())
                .isEqualTo(201);
        int antes = NUCLEO.retenciones.size();
        UUID otraOferta = publicacion(socio, fixtura.piezaAprobada(anuncianteDe(socio)), "120.00", 3, null);
        assertThat(comprarPorHttp(comprador, clave, oferta, "12.00", null, "c-2")
                        .statusCode())
                .as("importe")
                .isEqualTo(409);
        assertThat(comprarPorHttp(comprador, clave, otraOferta, "120.00", null, "c-2")
                        .statusCode())
                .as("producto")
                .isEqualTo(409);
        assertThat(comprarPorHttp(comprador, clave, oferta, "120.00", UUID.randomUUID(), "c-2")
                        .statusCode())
                .as("sucursal")
                .isEqualTo(409);
        var deOtra = comprarPorHttp(fixtura.usuario(), clave, oferta, "120.00", null, "c-2");
        assertThat(JSON.readTree(deOtra.body()).path("codigo").asText())
                .as("persona")
                .isEqualTo("AP-CU139-08");
        assertThat(NUCLEO.retenciones).hasSize(antes);
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    private HttpResponse<String> comprarPorHttp(
            UUID quien, String clave, UUID publicacion, String monto, UUID sucursal, String evidencia)
            throws Exception {
        String cuerpo = "{\"publicacionId\":\"" + publicacion + "\",\"cuentaBilleteraId\":\"" + billetera
                + "\",\"montoEsperado\":{\"monto\":\"" + monto + "\",\"moneda\":\"BOB\"}"
                + (sucursal == null ? "" : ",\"sucursalId\":\"" + sucursal + "\"")
                + (evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"") + "}";
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/publicidad/compras"))
                .header("Authorization", "Bearer " + HttpReal.token(quien, "PARTICIPANTE", "PARTICIPANTE"))
                .header("Idempotency-Key", clave)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        try (var cliente = HttpClient.newHttpClient()) {
            return cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
        }
    }
}
