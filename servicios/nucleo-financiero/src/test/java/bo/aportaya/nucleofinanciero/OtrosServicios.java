package bo.aportaya.nucleofinanciero;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Los otros servicios, por HTTP de verdad: DOBLE declarado (regla 65) de {@code entregas} ({@code GET
 * /cuentas-bancarias/mia} 5.2.0), {@code publicidad} ({@code verPerfilDeSocio}, {@code consultarRepresentacion}) y {@code
 * tarifas} ({@code POST /comisiones/cotizaciones}). Contesta lo que la prueba le diga por ruta; lo demas, 500.
 *
 * <p>Como la {@code tarifas} real, rechaza una cotizacion sin token (401), con una clave que no es UUID (400 AP-VAL-02) y
 * la segunda de dos simultaneas con la misma clave (409 AP-CU00-02). Que ella se comporta asi lo prueban sus propias
 * pruebas del pacto {@code nucleo-financiero-tarifas-cotizar-comision.json}; un doble mas permisivo ya tapo un defecto.
 */
final class OtrosServicios implements AutoCloseable {

    record Respuesta(int estado, String cuerpo, long demoraMs) {
        Respuesta(int estado, String cuerpo) {
            this(estado, cuerpo, 0);
        }
    }

    /** Lo que se le pidio cotizar a tarifas. */
    record Cotizacion(String clave, String cuerpo) {}

    /** Con una, las rutas de comisiones dejan de ser un doble: contesta la tarifas de verdad. */
    interface Tarifas {
        Respuesta responder(String ruta, String clave, String cuerpo);
    }

    volatile Tarifas tarifasReal;

    static final String COTIZACIONES = "/comisiones/cotizaciones";

    final List<Cotizacion> cotizaciones = new CopyOnWriteArrayList<>();
    private final Set<String> enCurso = ConcurrentHashMap.newKeySet();
    final Map<String, Respuesta> respuestas = new ConcurrentHashMap<>();
    final List<String> pedidos = new CopyOnWriteArrayList<>();
    private final HttpServer servidor;

    OtrosServicios() {
        try {
            servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        servidor.setExecutor(Executors.newCachedThreadPool());
        servidor.createContext("/", pedido -> {
            String ruta = pedido.getRequestURI().getPath();
            pedidos.add(pedido.getRequestMethod() + " " + ruta);
            byte[] recibido = pedido.getRequestBody().readAllBytes();
            var r = respuestas.getOrDefault(ruta, new Respuesta(500, "{}"));
            String enProceso = null;
            if (tarifasReal != null && ruta.startsWith("/comisiones/")) {
                r = tarifasReal.responder(
                        ruta,
                        pedido.getRequestHeaders().getFirst("Idempotency-Key"),
                        new String(recibido, StandardCharsets.UTF_8));
            } else if (COTIZACIONES.equals(ruta)) {
                String clave = pedido.getRequestHeaders().getFirst("Idempotency-Key");
                var rechazo = rechazoDeTarifas(pedido.getRequestHeaders().getFirst("Authorization"), clave);
                if (rechazo != null) {
                    r = rechazo;
                } else {
                    enProceso = clave;
                    cotizaciones.add(new Cotizacion(clave, new String(recibido, StandardCharsets.UTF_8)));
                }
            }
            try {
                Thread.sleep(r.demoraMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] cuerpo = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            pedido.getResponseHeaders().add("Content-Type", "application/json");
            pedido.sendResponseHeaders(r.estado(), cuerpo.length);
            if (enProceso != null) {
                enCurso.remove(enProceso);
            }
            try (var salida = pedido.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
    }

    private Respuesta rechazoDeTarifas(String autorizacion, String clave) {
        if (autorizacion == null || !autorizacion.startsWith("Bearer ")) {
            return new Respuesta(401, "{\"codigo\":\"AP-SES-01\"}");
        }
        try {
            UUID.fromString(clave);
        } catch (IllegalArgumentException | NullPointerException e) {
            return new Respuesta(400, "{\"codigo\":\"AP-VAL-02\"}");
        }
        return enCurso.add(clave) ? null : new Respuesta(409, "{\"codigo\":\"AP-CU00-02\"}");
    }

    String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    void contesta(String ruta, int estado, String cuerpo) {
        respuestas.put(ruta, new Respuesta(estado, cuerpo));
    }

    void tarda(String ruta, long ms) {
        var r = respuestas.get(ruta);
        respuestas.put(ruta, new Respuesta(r.estado(), r.cuerpo(), ms));
    }

    /** El concepto GRATUITO del tarifario: cotiza cero, como hoy el retiro, la carga y la compra. */
    void tarifaGratuita() {
        contesta(
                COTIZACIONES,
                201,
                """
                {"cotizacionId":"d5100000-0000-4000-8000-0000000000a4","montoComision":{"monto":"0.00","moneda":"BOB"},
                 "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"0.00","moneda":"BOB"},
                 "desglose":[],"validaHasta":"2099-01-01T00:00:00Z","esNueva":true}""");
    }

    /** A la operacion le falta su concepto. */
    void sinTarifa() {
        contesta(COTIZACIONES, 422, "{\"codigo\":\"AP-CU30-01\",\"mensaje\":\"no tiene su tarifa cargada\"}");
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
