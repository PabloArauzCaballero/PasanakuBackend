package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

    /**
     * Lo de adentro corre con el primer pedido detenido: para los demas esta muerto. Despues sigue, que es el caso peor:
     * no habia muerto, tardaba. Cubre las dos cosas con un solo efecto.
     */
    @ParameterizedTest(name = "reintento con publicidad muerta a mitad de la compra (saldo ya apartado: {0})")
    @ValueSource(booleans = {false, true})
    void muereAMitad(boolean yaApartado) throws Exception {
        String clave = UUID.randomUUID().toString();
        int antes = NUCLEO.retenciones.size();
        var enPlazo = new AtomicReference<HttpResponse<String>>();
        var alVencer = new ArrayList<HttpResponse<String>>();
        Runnable reintentos = () -> {
            NUCLEO.enElMedio = () -> {};
            NUCLEO.yaApartado = () -> {};
            enPlazo.set(pedir(clave, "c-1"));
            assertThat(segundosDeReserva(clave)).isBetween(1, 60);
            venceLaReserva(clave);
            var dos = Stream.of("c-2", "c-3")
                    .map(e -> CompletableFuture.supplyAsync(() -> pedir(clave, e)))
                    .toList();
            dos.forEach(d -> alVencer.add(d.join()));
        };
        if (yaApartado) {
            NUCLEO.yaApartado = reintentos;
        } else {
            NUCLEO.enElMedio = reintentos;
        }
        var lento = pedir(clave, "c-1");

        assertThat(codigoDe(enPlazo.get())).as("dentro del plazo").isEqualTo("AP-CU00-02");
        assertThat(alVencer.stream().filter(r -> r.statusCode() == 201)).isNotEmpty();
        assertThat(alVencer).allSatisfy(r -> assertThat(r.statusCode()).isIn(201, 409));
        var hecha =
                alVencer.stream().filter(r -> r.statusCode() == 201).findFirst().orElseThrow();
        assertThat(JSON.readTree(hecha.body()).path("estado").asText()).isEqualTo("RETENIDA");
        assertThat(lento.headers().firstValue("Idempotency-Replayed"))
                .as("perdio la reserva: contesta lo que quedo guardado, no lo suyo")
                .contains("true");
        assertThat(JSON.readTree(lento.body())).isEqualTo(JSON.readTree(hecha.body()));
        unaSolaCompra(clave, antes);
        assertThat(segundosDeReserva(clave)).as("la respuesta se guarda un dia").isGreaterThan(80_000);
    }

    @Test
    @DisplayName("reintento con publicidad muerta antes de registrar la compra, o después de hacerla: una sola compra")
    void muereEnLasPuntas() throws Exception {
        String hecha = UUID.randomUUID().toString();
        int antes = NUCLEO.retenciones.size();
        var primera = pedir(hecha, "c-1");
        dslFixtura.execute(
                "UPDATE publicidad.respuesta_idempotente SET codigo_http = 202, cuerpo_respuesta = '{}' WHERE clave_idempotencia = ?",
                hecha);
        venceLaReserva(hecha);
        assertThat(JSON.readTree(pedir(hecha, "c-2").body())).isEqualTo(JSON.readTree(primera.body()));
        unaSolaCompra(hecha, antes);

        String sinEmpezar = UUID.randomUUID().toString();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.respuesta_idempotente
                    (id, usuario_id, operacion, clave_idempotencia, hash_solicitud, codigo_http, cuerpo_respuesta, registrada_en, expira_en)
                SELECT gen_random_uuid(), usuario_id, operacion, ?, hash_solicitud, 202, '{}', now() - interval '2 minutes', now() - interval '1 minute'
                  FROM publicidad.respuesta_idempotente WHERE clave_idempotencia = ?
                """,
                sinEmpezar,
                hecha);
        assertThat(pedir(sinEmpezar, "c-3").statusCode()).isEqualTo(201);
        assertThat(NUCLEO.retenciones).as("son dos compras distintas").hasSize(antes + 2);
    }

    private void unaSolaCompra(String clave, int retencionesAntes) {
        assertThat(contar("SELECT count(*)::int FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave))
                .isEqualTo(1);
        assertThat(NUCLEO.retenciones).hasSize(retencionesAntes + 1);
        assertThat(stockReservado(oferta)).isEqualTo(1);
    }

    private void venceLaReserva(String clave) {
        dslFixtura.execute(
                "UPDATE publicidad.respuesta_idempotente SET registrada_en = now() - interval '2 minutes', expira_en = now() - interval '1 minute' WHERE clave_idempotencia = ?",
                clave);
    }

    private int segundosDeReserva(String clave) {
        return contar(
                "SELECT extract(epoch FROM expira_en - now())::int FROM publicidad.respuesta_idempotente WHERE clave_idempotencia = ?",
                clave);
    }

    private static String codigoDe(HttpResponse<String> r) throws Exception {
        return JSON.readTree(r.body()).path("codigo").asText();
    }

    private HttpResponse<String> pedir(String clave, String evidencia) {
        try {
            return comprarPorHttp(comprador, clave, oferta, "120.00", null, evidencia);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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
