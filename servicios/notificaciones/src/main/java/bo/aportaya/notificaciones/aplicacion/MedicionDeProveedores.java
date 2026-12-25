package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria.Resultado;
import bo.aportaya.notificaciones.dominio.Canal;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * E6 · Cuánto tarda y cómo termina cada llamada a un proveedor de mensajería: {@code aportaya.mensajeria.llamadas}.
 *
 * <p>Etiquetas de un catálogo corto y cerrado (proveedor, canal, adaptador, resultado). Nunca el destinatario, el envío ni
 * el código de error crudo del proveedor: serían datos de una persona o una serie nueva por mensaje.
 */
@Component
public class MedicionDeProveedores {

    static final String METRICA = "aportaya.mensajeria.llamadas";

    /** Cortes del histograma: el tiempo máximo del proveedor es 2 s ({@code envios.tiempo-maximo-del-proveedor}). */
    private static final Duration[] CORTES = {
        Duration.ofMillis(50),
        Duration.ofMillis(100),
        Duration.ofMillis(250),
        Duration.ofMillis(500),
        Duration.ofMillis(1000),
        Duration.ofMillis(2000),
        Duration.ofMillis(5000)
    };

    enum Fin {
        ACEPTADO,
        RECHAZADO,
        TIEMPO_AGOTADO,
        ERROR;

        static Fin de(Resultado r) {
            if (r.aceptado()) {
                return ACEPTADO;
            }
            return switch (r.codigoError() == null ? "" : r.codigoError()) {
                case "TIEMPO_AGOTADO" -> TIEMPO_AGOTADO;
                case "ERROR_DEL_ADAPTADOR", "INTERRUMPIDO", "PROVEEDOR_NO_DISPONIBLE" -> ERROR;
                default -> RECHAZADO;
            };
        }
    }

    private final MeterRegistry metricas;
    private final AdaptadoresConectados adaptadores;

    public MedicionDeProveedores(MeterRegistry metricas, AdaptadoresConectados adaptadores) {
        this.metricas = metricas;
        this.adaptadores = adaptadores;
    }

    public void registrar(String proveedor, Canal canal, Resultado resultado, Duration duracion) {
        serie(proveedor, canal, Fin.de(resultado)).record(duracion);
    }

    /** Deja las series en cero antes de la primera llamada: sin eso, Prometheus no ve crecer la primera falla. */
    public void preparar(String proveedor, List<String> canales) {
        for (String canal : canales) {
            for (Fin fin : Fin.values()) {
                serie(proveedor, Canal.valueOf(canal), fin);
            }
        }
    }

    private Timer serie(String proveedor, Canal canal, Fin fin) {
        return Timer.builder(METRICA)
                .description("Llamadas a proveedores de mensajeria, por como terminaron")
                .tag("proveedor", proveedor)
                .tag("canal", canal.name())
                .tag(
                        "adaptador",
                        adaptadores.de(proveedor, List.of(canal.name())).name())
                .tag("resultado", fin.name())
                .serviceLevelObjectives(CORTES)
                .register(metricas);
    }
}
