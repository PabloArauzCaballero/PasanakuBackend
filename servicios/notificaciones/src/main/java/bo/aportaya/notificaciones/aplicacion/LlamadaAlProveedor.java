package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * CU-83, paso 2: la llamada al proveedor, FUERA de toda transaccion de la base y cortada a
 * {@code tiempoMaximoDelProveedor} (R9-09). Pieza de {@link CU83DespacharLote}, no un bean.
 */
final class LlamadaAlProveedor {

    /** Donde corre la llamada al proveedor, para poder cortarla al tiempo maximo (hilos virtuales, ADR-015). */
    private static final ExecutorService LLAMADAS = Executors.newVirtualThreadPerTaskExecutor();

    private final AdaptadorMensajeria adaptador;
    private final Duration tiempoMaximoDelProveedor;

    LlamadaAlProveedor(AdaptadorMensajeria adaptador, Duration tiempoMaximoDelProveedor) {
        this.adaptador = adaptador;
        this.tiempoMaximoDelProveedor = tiempoMaximoDelProveedor;
    }

    /**
     * La llamada al proveedor, cortada a {@code tiempoMaximoDelProveedor}. Lo que no contesta a tiempo, o revienta,
     * cuenta como no aceptado: se reprograma con la MISMA clave, y si el proveedor si lo habia aceptado, lo reconoce.
     */
    AdaptadorMensajeria.Resultado enviarConTiempoMaximo(String proveedor, EnCola item) {
        CompletableFuture<AdaptadorMensajeria.Resultado> llamada = CompletableFuture.supplyAsync(
                () -> adaptador.enviar(
                        proveedor, item.canal(), item.destinatario(), item.envioId(), item.claveIdempotencia()),
                LLAMADAS);
        try {
            return llamada.get(tiempoMaximoDelProveedor.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException sinRespuesta) {
            llamada.cancel(true);
            return new AdaptadorMensajeria.Resultado(false, null, "TIEMPO_AGOTADO");
        } catch (ExecutionException caido) {
            // El adaptador que revienta es un proveedor que no acepto: mismo camino que un rechazo.
            return new AdaptadorMensajeria.Resultado(false, null, "ERROR_DEL_ADAPTADOR");
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            llamada.cancel(true);
            return new AdaptadorMensajeria.Resultado(false, null, "INTERRUMPIDO");
        }
    }
}
