package bo.aportaya.erp.trabajos;

import bo.aportaya.erp.aplicacion.PonerAlDiaElLibro;
import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Falta;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Pendiente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Una vez por dia: informa al libro los documentos que falten, vuelve a mandar lo que quedo sin respuesta y dice cuantos
 * documentos del ERP siguen sin asiento (ADR-096).
 *
 * <p>Metrica {@code aportaya.erp.libro.control}, etiquetas {@code hallazgo} ({@code sin_informar}, {@code sin_asiento},
 * {@code revertido_en_libro} si Contabilidad revirtio el asiento de un documento que aca sigue vigente,
 * {@code no_informado} si un documento no se pudo informar y {@code fallos} si no pudo correr) y {@code hecho}.
 * {@code .ultimo_exito_epoch_segundos} dice cuando termino bien por ultima vez.
 */
@Component
@ConditionalOnProperty(name = "aportaya.erp.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class ControlDiarioDelLibro {

    static final String METRICA = "aportaya.erp.libro.control";

    private static final Logger LOG = LoggerFactory.getLogger(ControlDiarioDelLibro.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000e15");
    private static final int POR_TANDA = 200;

    private final PonerAlDiaElLibro libro;
    private final MeterRegistry metricas;
    private final int reenviarTrasDias;
    private final Reloj reloj;
    private final AtomicLong ultimoExito = new AtomicLong();

    /** @param reenviarTrasDias menos que lo que el tema guarda un mensaje (7 dias por omision en Kafka) */
    public ControlDiarioDelLibro(
            PonerAlDiaElLibro libro,
            MeterRegistry metricas,
            @Value("${aportaya.erp.trabajos.control-libro.reenviar-tras-dias:6}") int reenviarTrasDias,
            Reloj reloj) {
        this.libro = libro;
        this.metricas = metricas;
        this.reenviarTrasDias = reenviarTrasDias;
        this.reloj = reloj;
        // En cero desde el arranque: el primer hallazgo se ve como un aumento, tambien despues de un reinicio.
        contar("fallos", "", 0);
        for (var hecho : HechoContable.Tipo.values()) {
            contar("sin_informar", hecho.name(), 0);
            contar("no_informado", hecho.name(), 0);
        }
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.erp.trabajos.control-libro.cron:0 40 4 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "erp-control-libro", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int informados = informarLoQueFalta();
            int reenviados = libro.reenviar(reenviarTrasDias, contexto());
            var control = libro.controlar(contexto());
            avisar("sin_informar", control.sinInformar());
            avisar("sin_asiento", control.sinAsiento());
            avisar("revertido_en_libro", control.revertidosEnElLibro());
            LOG.info(
                    "ERP contra el libro: informados={} reenviados={} sin_informar={} sin_asiento={} revertido_en_libro={}",
                    informados,
                    reenviados,
                    total(control.sinInformar()),
                    total(control.sinAsiento()),
                    total(control.revertidosEnElLibro()));
            ultimoExito.set(reloj.ahora().getEpochSecond());
        } catch (RuntimeException fallo) {
            contar("fallos", "", 1);
            LOG.warn(
                    "ERP contra el libro: el control no termino: {}",
                    fallo.getClass().getSimpleName());
        }
    }

    private int informarLoQueFalta() {
        int informados = 0;
        Optional<Pendiente> ultimo = Optional.empty();
        List<Pendiente> tanda;
        do {
            tanda = libro.sinInformar(ultimo, POR_TANDA, contexto());
            for (Pendiente pendiente : tanda) {
                informados += informar(pendiente) ? 1 : 0;
                ultimo = Optional.of(pendiente);
            }
        } while (tanda.size() == POR_TANDA);
        return informados;
    }

    private boolean informar(Pendiente pendiente) {
        try {
            return libro.informar(pendiente, contexto());
        } catch (RuntimeException fallo) {
            contar("no_informado", pendiente.hecho().name(), 1);
            // Solo el identificador: ni importes ni nombres (regla 90.2.1).
            LOG.warn(
                    "ERP contra el libro: {} {} no se informo: {}",
                    pendiente.hecho(),
                    pendiente.id(),
                    fallo.getClass().getSimpleName());
            return false;
        }
    }

    private void avisar(String hallazgo, List<Falta> faltas) {
        for (Falta falta : faltas) {
            contar(hallazgo, falta.hecho(), falta.cuantos());
            LOG.warn("ERP contra el libro: {} {}={}", hallazgo, falta.hecho(), falta.cuantos());
        }
    }

    private void contar(String hallazgo, String hecho, int cuantos) {
        metricas.counter(METRICA, "hallazgo", hallazgo, "hecho", hecho).increment(cuantos);
    }

    private static int total(List<Falta> faltas) {
        return faltas.stream().mapToInt(Falta::cuantos).sum();
    }

    private static ContextoSesion contexto() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }
}
