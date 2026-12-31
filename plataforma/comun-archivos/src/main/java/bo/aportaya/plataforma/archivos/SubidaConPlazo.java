package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.PlazosDeSubida;
import io.minio.MinioAsyncClient;
import io.minio.PutObjectArgs;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import okhttp3.Dispatcher;
import okhttp3.HttpUrl;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Response;

/**
 * Guardar con un plazo unico (ubicacion del bucket, subida y partes) y sin dejar nada en vuelo: cuando vuelve, ningun pedido
 * de esa subida sigue vivo ni retiene sus bytes, asi quien subio puede soltar su lugar en memoria (condicion 127).
 *
 * <p>No hay cola de pedidos: cuantos hay a la vez ya lo acota quien sube, y uno en cola no se puede soltar.
 */
final class SubidaConPlazo {

    /** Lo que se le deja al aviso de «descartá las partes» cuando el plazo ya vencio. */
    private static final int PARA_DESCARTAR_MS = 500;

    /** Hasta cuando vale cada objeto que se esta guardando. */
    private final Map<String, Long> limites = new ConcurrentHashMap<>();

    private final OkHttpClient http;
    private final MinioAsyncClient cliente;

    SubidaConPlazo(String url, String usuario, String clave, OkHttpClient base) {
        var sinCola = new Dispatcher();
        sinCola.setMaxRequests(Integer.MAX_VALUE);
        sinCola.setMaxRequestsPerHost(Integer.MAX_VALUE);
        this.http = base.newBuilder()
                .callTimeout(PlazosDeSubida.GUARDADO)
                .dispatcher(sinCola)
                .addInterceptor(this::soloDentroDelPlazo)
                .build();
        this.cliente = MinioAsyncClient.builder()
                .endpoint(url)
                .credentials(usuario, clave)
                .httpClient(http)
                .build();
    }

    /** @param limite instante de {@link System#nanoTime()} en que vence todo el guardado. */
    void subir(PutObjectArgs pedido, long limite) throws Exception {
        String objeto = pedido.object();
        limites.put(objeto, limite);
        try {
            var subida = cliente.putObject(pedido);
            try {
                subida.get(limite - System.nanoTime(), TimeUnit.NANOSECONDS);
            } catch (TimeoutException | InterruptedException cortada) {
                limites.put(objeto, System.nanoTime());
                http.dispatcher().runningCalls().stream()
                        .filter(llamada -> vencido(llamada.request().url()))
                        .forEach(llamada -> llamada.cancel());
                // Hasta que no termine, sus bytes siguen retenidos: no se devuelve antes.
                subida.handle((hecho, fallo) -> fallo).join();
                throw cortada;
            }
        } finally {
            limites.remove(objeto);
        }
    }

    /** Ningun pedido sale despues de vencido; el de descartar partes si, pero corto. */
    private Response soloDentroDelPlazo(Interceptor.Chain cadena) throws IOException {
        var pedido = cadena.request();
        if (!vencido(pedido.url())) {
            return cadena.proceed(pedido);
        }
        if (!"DELETE".equals(pedido.method())) {
            throw new IOException("plazo de guardado vencido");
        }
        return cadena.withConnectTimeout(PARA_DESCARTAR_MS, TimeUnit.MILLISECONDS)
                .withWriteTimeout(PARA_DESCARTAR_MS, TimeUnit.MILLISECONDS)
                .withReadTimeout(PARA_DESCARTAR_MS, TimeUnit.MILLISECONDS)
                .proceed(pedido);
    }

    /** La ubicacion del bucket no nombra al objeto: esta vencida cuando lo estan todos los que se guardan. */
    private boolean vencido(HttpUrl url) {
        long ahora = System.nanoTime();
        if (url.queryParameterNames().contains("location")) {
            return limites.values().stream().allMatch(limite -> limite - ahora <= 0);
        }
        String ruta = String.join("/", url.pathSegments());
        return limites.entrySet().stream()
                .anyMatch(uno -> ruta.endsWith("/" + uno.getKey()) && uno.getValue() - ahora <= 0);
    }
}
