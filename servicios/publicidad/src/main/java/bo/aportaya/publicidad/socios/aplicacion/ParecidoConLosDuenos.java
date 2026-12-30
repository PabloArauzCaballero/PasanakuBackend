package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.DocumentosEnKyc;
import bo.aportaya.publicidad.socios.dominio.DocumentosEnKyc.Comparacion;
import bo.aportaya.publicidad.socios.dominio.NombreDePersona;
import bo.aportaya.publicidad.socios.infraestructura.PartesDeclaradasRepositorio.Dueno;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Si una persona es uno de los duenos declarados (condicion 190): por documento, que compara kyc, y por nombre, que da identidad.
 * Alcanza con uno: un documento con un digito cambiado y el mismo nombre tambien es la misma persona. Un nombre solo parecido no
 * alcanza.
 *
 * <p>Se pregunta a los dos a la vez y con un solo plazo, que incluye conseguir la credencial: quien consulta espera 2 segundos. Si
 * falta una respuesta es 503, salvo que la otra ya haya dicho que si.
 */
@Component
public class ParecidoConLosDuenos {

    private static final int HILOS = 8;
    private static final int EN_ESPERA = 64;

    /** De plataforma y acotados: con la cola llena la pregunta se da por no contestada, que es 503. */
    private final ThreadPoolExecutor hilos =
            new ThreadPoolExecutor(HILOS, HILOS, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(EN_ESPERA));

    private final DocumentosEnKyc kyc;
    private final AccesosDeIdentidad identidad;
    private final Duration plazo;

    public ParecidoConLosDuenos(
            DocumentosEnKyc kyc,
            AccesosDeIdentidad identidad,
            @Value("${aportaya.socios.vinculos.plazo}") Duration plazo) {
        this.kyc = kyc;
        this.identidad = identidad;
        this.plazo = plazo;
        hilos.allowCoreThreadTimeOut(true);
    }

    @PreDestroy
    void cerrar() {
        hilos.shutdown();
    }

    /** Si es uno de los duenos, y si ademas quedo algun documento suyo sin poder comparar. */
    public record Cotejado(boolean coincide, boolean sinDocumento) {}

    public boolean es(UUID usuarioId, List<Dueno> duenos) {
        return !duenos.isEmpty() && cotejar(usuarioId, duenos).coincide();
    }

    /** Sin duenos declarados igual pregunta a kyc: hace falta saber si la persona tiene un documento que comparar. */
    public Cotejado cotejar(UUID usuarioId, List<Dueno> duenos) {
        var documentos = duenos.stream().map(Dueno::documento).distinct().toList();
        long limite = System.nanoTime() + plazo.toNanos();
        var porDocumento =
                aparte(() -> kyc.comparar(usuarioId, documentos).orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida));
        var porNombre = duenos.isEmpty()
                ? CompletableFuture.completedFuture(false)
                : aparte(() -> mismoNombre(usuarioId, duenos));
        var documento = esperar(porDocumento, limite);
        if (documento != null && documento.coincide()) {
            return new Cotejado(true, false);
        }
        Boolean nombre = esperar(porNombre, limite);
        boolean sinDocumento = documento == Comparacion.SIN_COMPARAR;
        if (Boolean.TRUE.equals(nombre)) {
            return new Cotejado(true, sinDocumento);
        }
        if (documento == null || nombre == null) {
            throw CU143AltaDeSocioConKyb.dependenciaCaida();
        }
        return new Cotejado(false, sinDocumento);
    }

    /** Si identidad no conoce a la persona no hay con que comparar: es lo mismo que no haber respondido. */
    private boolean mismoNombre(UUID usuarioId, List<Dueno> duenos) {
        var persona = identidad.consultar(List.of(usuarioId)).stream()
                .flatMap(List::stream)
                .filter(p -> p.usuarioId().equals(usuarioId))
                .findFirst()
                .orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida);
        return duenos.stream()
                .anyMatch(d -> NombreDePersona.comparar(persona.nombres(), persona.apellidos(), d.nombre())
                        .filter(p -> p == NombreDePersona.Parecido.IGUAL)
                        .isPresent());
    }

    /** Con la traza de quien llama, para que la bitacora del cliente se pueda cruzar. */
    private <T> CompletableFuture<T> aparte(Supplier<T> pregunta) {
        Map<String, String> traza = MDC.getCopyOfContextMap();
        Supplier<T> conTraza = () -> {
            if (traza != null) {
                MDC.setContextMap(traza);
            }
            try {
                return pregunta.get();
            } finally {
                MDC.clear();
            }
        };
        try {
            return CompletableFuture.supplyAsync(conTraza, hilos);
        } catch (RejectedExecutionException colaLlena) {
            return CompletableFuture.failedFuture(colaLlena);
        }
    }

    /** Nulo si no contesto a tiempo o fallo. */
    private static <T> T esperar(CompletableFuture<T> pregunta, long limite) {
        try {
            return pregunta.completeOnTimeout(null, Math.max(0, limite - System.nanoTime()), TimeUnit.NANOSECONDS)
                    .join();
        } catch (CompletionException noRespondio) {
            return null;
        }
    }
}
