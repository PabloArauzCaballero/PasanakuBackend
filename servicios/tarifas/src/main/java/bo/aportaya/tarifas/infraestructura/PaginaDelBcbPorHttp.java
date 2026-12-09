package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Descarga la portada del BCB (D29). Un solo GET por vuelta, con tiempo maximo de conexion y de respuesta y con tope de
 * tamano: una pagina que no cabe en el tope no es la pagina que se espera. Sin reintentos propios: la tarea corre dos
 * veces al dia y cada vuelta es idempotente (regla 98.2.2).
 *
 * <p>No manda ningun dato de personas: el unico encabezado propio es el nombre del cliente.
 */
@Component
public class PaginaDelBcbPorHttp implements PaginaOficialDelBcb {

    private final URI url;
    private final Duration tiempoMaximo;
    private final int topeDeBytes;
    private final HttpClient cliente;

    public PaginaDelBcbPorHttp(
            @Value("${aportaya.tarifas.tipo-cambio.bcb.url}") String url,
            @Value("${aportaya.tarifas.tipo-cambio.bcb.tiempo-maximo}") Duration tiempoMaximo,
            @Value("${aportaya.tarifas.tipo-cambio.bcb.tope-bytes}") int topeDeBytes) {
        this.url = URI.create(url);
        this.tiempoMaximo = tiempoMaximo;
        this.topeDeBytes = topeDeBytes;
        this.cliente = HttpClient.newBuilder()
                .connectTimeout(tiempoMaximo)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public Descarga descargar() {
        var pedido = HttpRequest.newBuilder(url)
                .timeout(tiempoMaximo)
                .header("User-Agent", "aportaya-tarifas/1.0")
                .header("Accept", "text/html")
                .GET()
                .build();
        try {
            HttpResponse<InputStream> respuesta = cliente.send(pedido, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream cuerpo = respuesta.body()) {
                if (respuesta.statusCode() != 200) {
                    throw new CotizacionOficialNoDisponible("el BCB respondio " + respuesta.statusCode());
                }
                byte[] bytes = cuerpo.readNBytes(topeDeBytes + 1);
                if (bytes.length > topeDeBytes) {
                    throw new CotizacionOficialNoDisponible("la pagina del BCB excede el tamano tolerado");
                }
                return new Descarga(url.toString(), new String(bytes, StandardCharsets.UTF_8));
            }
        } catch (IOException caida) {
            throw new CotizacionOficialNoDisponible("no se pudo descargar la pagina del BCB", caida);
        } catch (InterruptedException interrumpida) {
            Thread.currentThread().interrupt();
            throw new CotizacionOficialNoDisponible("la descarga de la pagina del BCB se interrumpio", interrumpida);
        }
    }
}
