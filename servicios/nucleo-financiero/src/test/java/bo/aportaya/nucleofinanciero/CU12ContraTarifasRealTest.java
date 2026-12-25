package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * CU-12 y CU-11 · el pago por QR en un local y el retiro con costo, por HTTP y con el rol real, contra la {@code tarifas}
 * REAL ({@link TarifasReal}). {@link OtrosServicios} solo reenvia: cambia el token de la prueba por uno firmado para la
 * misma persona, y el tarifario GENERAL por el sintetico. Clave, cuerpo y respuesta pasan sin tocar.
 */
@TestPropertySource(properties = "aportaya.qr.comision-en-el-local=TARIFARIO")
class CU12ContraTarifasRealTest extends BaseDeNegocioPorQr {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final Set<String> clavesUsadas = ConcurrentHashMap.newKeySet();
    private String tarifaDeCompra;
    private String tarifaDeRetiro;

    @BeforeAll
    static void levantar() throws Exception {
        TarifasReal.levantar();
    }

    @AfterAll
    static void apagar() throws Exception {
        TarifasReal.apagar();
    }

    @BeforeEach
    void reenviar() {
        tarifaDeCompra = TarifasReal.tarifario(dslFixtura, "COMPRA_A_ALIADO", "0.05");
        tarifaDeRetiro = TarifasReal.tarifario(dslFixtura, "RETIRO_EJECUTADO", "0.03");
        clavesUsadas.clear();
        otros.tarifasReal = (ruta, clave, cuerpo) -> {
            clavesUsadas.add(String.valueOf(clave));
            String codigo = cuerpo.contains("RETIRO_EJECUTADO") ? tarifaDeRetiro : tarifaDeCompra;
            var pedido = HttpRequest.newBuilder(URI.create(TarifasReal.url() + ruta))
                    .header("Authorization", "Bearer " + TarifasReal.token(persona, "PARTICIPANTE", "BILLETERA_OPERAR"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo.replace("GENERAL", codigo)));
            if (clave != null) {
                pedido.header("Idempotency-Key", clave);
            }
            try {
                var r = HTTP.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
                return new OtrosServicios.Respuesta(r.statusCode(), r.body());
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        };
    }

    @AfterEach
    void volverAlDoble() {
        otros.tarifasReal = null;
    }

    @Test
    @DisplayName(
            "reintento · tarifas real: el pago por QR cobra su comision, el asiento cuadra y repetirlo no paga dos veces")
    void pagoPorQr() {
        String contenido = qr("120.00");
        UUID clave = UUID.randomUUID();

        var pagado = pagar(persona, billetera, contenido, "120.00", clave);
        var otraVez = pagar(persona, billetera, contenido, "120.00", clave);

        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(otraVez.json().path("transaccionId")).isEqualTo(pagado.json().path("transaccionId"));
        var asiento =
                asientoDe(UUID.fromString(pagado.json().path("transaccionId").asText()));
        System.out.println("E1 TARIFAS REAL pago por QR -> " + asiento);
        assertThat(asiento)
                .containsExactlyInAnyOrder(
                        "PASIVO debe=120.00 haber=0.00 BOB",
                        "INGRESO debe=0.00 haber=6.00 BOB",
                        "PASIVO debe=0.00 haber=114.00 BOB");
        assertThat(pagosDe(persona)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia · tarifas real: seis toques al pagar dan seis veces el mismo comprobante, nunca «no se cobro»")
    void seisToques() throws Exception {
        String contenido = qr(null);
        UUID clave = UUID.randomUUID();
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> pagar(persona, billetera, contenido, "50.00", clave));
        }
        var comprobantes = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
                comprobantes.add(f.get().json().path("transaccionId").asText());
            }
        }
        assertThat(comprobantes).containsOnly(comprobantes.get(0));
        assertThat(saldos(billetera)).isEqualTo("950.00/0.00");
    }

    @Test
    @DisplayName(
            "concurrencia · tarifas real: el retiro cobra el precio que se mostro, y cuatro envios juntos son una sola orden")
    void retiroConCosto() throws Exception {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var vista = enviar(
                persona,
                "/billetera/cotizaciones",
                clave,
                """
                {"operacion":"RETIRO","cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"}}"""
                        .formatted(billetera));
        assertThat(vista.estado()).as(vista.crudo()).isEqualTo(200);
        assertThat(vista.json().at("/costoTotal/monto").asText()).isEqualTo("3.00");
        String evidencia = evidencia(destino, "100.00", clave);
        String cuerpo =
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"},"instrumentoDestinoId":"%s",
                 "cotizacionId":"%s","evidenciaMfa":"%s"}"""
                        .formatted(
                                billetera,
                                destino,
                                vista.json().path("cotizacionId").asText(),
                                evidencia);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 4; i++) {
            tareas.add(() -> enviar(persona, "/billetera/retiros", clave, cuerpo));
        }

        var ordenes = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
                assertThat(f.get().json().at("/montoNeto/monto").asText()).isEqualTo("97.00");
                ordenes.add(f.get().json().path("ordenRetiroId").asText());
            }
        }

        assertThat(ordenes).containsOnly(ordenes.get(0));
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    /** Otra cuenta le pide a tarifas, directo, un precio por Bs 1 con la referencia y la clave de la operacion legitima. */
    private void plantar(String codigo, String hecho, String tipo, UUID referencia, UUID clave) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create(TarifasReal.url() + "/comisiones/cotizaciones"))
                .header(
                        "Authorization",
                        "Bearer " + TarifasReal.token(UUID.randomUUID(), "PARTICIPANTE", "BILLETERA_OPERAR"))
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", clave.toString())
                .POST(HttpRequest.BodyPublishers.ofString(
                        """
                        {"codigoTarifario":"%s","hechoGenerador":"%s","referenciaTipo":"%s","referenciaId":"%s",
                         "montoBase":{"monto":"1.00","moneda":"BOB"}}"""
                                .formatted(codigo, hecho, tipo, referencia)))
                .build();
        var r = HTTP.send(pedido, HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    }

    private static UUID v3(String texto) {
        return UUID.nameUUIDFromBytes(texto.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "rechaza · R-TAR-23: otra cuenta cotizo antes por Bs 1; pagar 120 por QR le deja 114 al negocio, no 119,95")
    void cotizacionAjenaEnElQr() throws Exception {
        String contenido = qr("120.00");
        UUID clave = UUID.randomUUID();
        UUID pago = v3("pago-qr-negocio|" + persona + "|" + clave);
        plantar(tarifaDeCompra, "COMPRA_A_ALIADO", "TRANSACCION_BILLETERA", pago, v3("comision:" + pago));

        var pagado = pagar(persona, billetera, contenido, "120.00", clave);

        assertThat(clavesUsadas).contains(v3("comision:" + pago).toString());
        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("114.00/0.00");
        System.out.println(
                "E1 R-TAR-23 QR: plantada por 1.00; pago de 120.00 -> negocio " + saldos(cuentaDelNegocio()));
    }

    @Test
    @DisplayName("rechaza · R-TAR-23: otra cuenta cotizo antes por Bs 1; retirar 100 cuesta 3 y deja 97, no 99,97")
    void cotizacionAjenaEnElRetiro() throws Exception {
        UUID clave = UUID.randomUUID();
        var cien = EscenarioDeRetiro.bob("100.00");
        UUID deTarifas = v3("cotizacion|RETIRO_EJECUTADO|" + billetera + "|" + cien + "|" + clave);
        plantar(tarifaDeRetiro, "RETIRO_EJECUTADO", "ORDEN_RETIRO", billetera, deTarifas);

        var vista = enviar(
                persona,
                "/billetera/cotizaciones",
                clave,
                """
                {"operacion":"RETIRO","cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"}}"""
                        .formatted(billetera));

        assertThat(clavesUsadas).contains(deTarifas.toString());
        assertThat(vista.estado()).as(vista.crudo()).isEqualTo(200);
        assertThat(vista.json().at("/costoTotal/monto").asText()).isEqualTo("3.00");
        assertThat(vista.json().at("/neto/monto").asText()).isEqualTo("97.00");
        System.out.println("E1 R-TAR-23 retiro: plantada por 1.00; retiro de 100.00 -> neto "
                + vista.json().at("/neto/monto").asText());
    }
}
