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
    /** E6: cuanto tardo y como termino cada llamada. */
    private final MedicionDeProveedores medicion;

    LlamadaAlProveedor(
            AdaptadorMensajeria adaptador, Duration tiempoMaximoDelProveedor, MedicionDeProveedores medicion) {
        this.adaptador = adaptador;
        this.tiempoMaximoDelProveedor = tiempoMaximoDelProveedor;
        this.medicion = medicion;
    }

    /**
     * La llamada al proveedor, cortada a {@code tiempoMaximoDelProveedor}. Lo que no contesta a tiempo, o revienta,
     * cuenta como no aceptado: se reprograma con la MISMA clave, y si el proveedor si lo habia aceptado, lo reconoce.
     */
    AdaptadorMensajeria.Resultado enviarConTiempoMaximo(String proveedor, EnCola item) {
        long inicio = System.nanoTime();
        AdaptadorMensajeria.Resultado resultado = llamar(proveedor, item);
        medicion.registrar(proveedor, item.canal(), resultado, Duration.ofNanos(System.nanoTime() - inicio));
        return resultado;
    }

    private AdaptadorMensajeria.Resultado llamar(String proveedor, EnCola item) {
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
