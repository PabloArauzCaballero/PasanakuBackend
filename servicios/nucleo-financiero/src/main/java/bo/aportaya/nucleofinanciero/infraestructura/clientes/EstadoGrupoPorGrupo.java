package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * El respaldo de la pregunta unica (condicion 228): el estado de pagos de cada grupo de la persona, de a varios y con su token. Se
 * usa solo si {@code aportes} es anterior a la 4.7.0, por ejemplo tras volver atras una version. No saber es vacio, nunca cero: un
 * solo grupo sin respuesta, la cola llena, el plazo vencido o una lista que puede venir cortada.
 */
final class EstadoGrupoPorGrupo {

    /** Tope de consultas de estado simultaneas de todo el proceso: aportes tiene 20 conexiones a la base. */
    private static final int CONSULTAS_A_LA_VEZ = 8;
    /** Las que esperan, de todas las personas. Pasado esto no se encola: se contesta que no se sabe. */
    private static final int EN_ESPERA = 100;
    /** {@code grupos} lista hasta cincuenta y no avisa que corto: con cincuenta justos el total podria estar incompleto. */
    private static final int LO_MAS_QUE_LISTA_GRUPOS = 50;
    /** Para todo: los grupos y el estado de cada uno. */
    private static final Duration PLAZO = Duration.ofSeconds(3);

    private final ClienteDeServicio grupos;
    private final ClienteDeServicio aportes;
    private final ThreadPoolExecutor aLaVez;

    EstadoGrupoPorGrupo(ClienteDeServicio grupos, ClienteDeServicio aportes) {
        this.grupos = grupos;
        this.aportes = aportes;
        this.aLaVez = new ThreadPoolExecutor(
                CONSULTAS_A_LA_VEZ,
                CONSULTAS_A_LA_VEZ,
                1,
                TimeUnit.MINUTES,
                new ArrayBlockingQueue<>(EN_ESPERA),
                Thread.ofPlatform().daemon().name("estado-de-pagos-", 0).factory());
        aLaVez.allowCoreThreadTimeOut(true);
    }

    /** El estado de TODOS sus grupos, o vacio. */
    Optional<List<Estado>> deQuienPregunta() {
        long limite = System.nanoTime() + PLAZO.toNanos();
        Supplier<Optional<Participacion[]>> susGrupos =
                () -> grupos.consultar("/grupos/participaciones", Participacion[].class);
        var lista = juntar(limite, List.of(susGrupos));
        if (lista.isEmpty() || lista.get().getFirst().length >= LO_MAS_QUE_LISTA_GRUPOS) {
            return Optional.empty();
        }
        List<Supplier<Optional<Estado>>> consultas = new ArrayList<>();
        for (Participacion p : lista.get().getFirst()) {
            consultas.add(
                    () -> aportes.consultar("/aportes/participantes/" + p.participanteId() + "/estado", Estado.class)
                            // Un 200 sin el conteo es un cuerpo ilegible, no «cero obligaciones».
                            .filter(e -> e.obligacionesAbiertas() != null));
        }
        return juntar(limite, consultas);
    }

    /** Todas las respuestas, o vacio con la primera que falta. Al salir no queda nada de esta persona en la fila. */
    private <T> Optional<List<T>> juntar(long limite, List<Supplier<Optional<T>>> consultas) {
        BlockingQueue<Optional<T>> llegadas = new LinkedBlockingQueue<>();
        List<Future<?>> pedidas = new ArrayList<>();
        // La marca de este pedido: cancelar desde el hilo de la peticion llega tarde si los trabajadores ya vaciaron la
        // fila.
        var falto = new AtomicBoolean();
        try {
            for (var consulta : consultas) {
                pedidas.add(aLaVez.submit(conLaSesionDeQuienPregunta(() -> {
                    Optional<T> llegada = falto.get() ? Optional.empty() : sinExcepcion(consulta);
                    if (llegada.isEmpty()) {
                        falto.set(true);
                    }
                    llegadas.add(llegada);
                })));
            }
            List<T> todas = new ArrayList<>();
            while (todas.size() < consultas.size()) {
                Optional<T> una = llegadas.poll(limite - System.nanoTime(), TimeUnit.NANOSECONDS);
                if (una == null || una.isEmpty()) {
                    return Optional.empty();
                }
                todas.add(una.get());
            }
            return Optional.of(todas);
        } catch (InterruptedException cortado) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (java.util.concurrent.RejectedExecutionException filaLlena) {
            return Optional.empty();
        } finally {
            pedidas.forEach(p -> p.cancel(true));
            aLaVez.purge();
        }
    }

    private static <T> Optional<T> sinExcepcion(Supplier<Optional<T>> consulta) {
        try {
            return consulta.get();
        } catch (RuntimeException noContesto) {
            // Ya lo anoto el cliente.
            return Optional.empty();
        }
    }

    /** El token y la traza viven en el hilo de la peticion: se llevan al del grupo y se quitan al terminar. */
    private static Runnable conLaSesionDeQuienPregunta(Runnable consulta) {
        var sesion = SecurityContextHolder.createEmptyContext();
        sesion.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        var registro = MDC.getCopyOfContextMap();
        return () -> {
            SecurityContextHolder.setContext(sesion);
            if (registro != null) {
                MDC.setContextMap(registro);
            }
            try {
                consulta.run();
            } finally {
                SecurityContextHolder.clearContext();
                MDC.clear();
            }
        };
    }

    void cerrar() {
        aLaVez.shutdownNow();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Participacion(UUID participanteId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Estado(Integer obligacionesAbiertas, String deudaVigente, String porAportar, String moneda) {}
}
