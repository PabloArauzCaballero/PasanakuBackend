package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.Resultado;
import bo.aportaya.aportes.consumo.ConsumidorDePeriodoAbiertoKafka;
import bo.aportaya.aportes.consumo.RelecturaDePeriodosAbiertosKafka;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * R8-13 · la red de seguridad de las cuotas: un periodo que {@code grupos} abrio y cuyo {@code grupos.periodo_abierto}
 * {@code aportes} nunca proceso (el manejador de errores de la plataforma confirma el offset al agotar su backoff, sin cola
 * muerta todavia) quedaria ABIERTO y sin cuotas para siempre. Esta vuelta relee el topico desde el principio
 * ({@link RelecturaDePeriodosAbiertosKafka}) y pasa cada evento por el MISMO caso de uso del listener
 * ({@link CU21AbrirCuotaDelPeriodo}): el que ya tiene su marca de consumido sale DUPLICADO sin tocar nada; el que no, genera
 * sus cuotas por el camino idempotente (periodo + cupo unicos).
 *
 * <p><b>Correccion, no lock:</b> ShedLock ahorra trabajo; dos vueltas a la vez no duplican nada porque la marca de consumido
 * y la unicidad de la cuota estan en la base. Tope natural: los offsets finales tomados al empezar; plazo de lectura
 * {@code aportaya.aportes.trabajos.reconciliacion-periodos.plazo} (por omision 2 minutos). Un evento ilegible o que no
 * cierra (estado distinto de ABIERTO, sin cupos) se cuenta como rechazado y la vuelta sigue con los demas.
 *
 * <p><b>Visibilidad (regla 96.7.4):</b> traza en el MDC ({@code trazaId}), un renglon por vuelta con los conteos (solo
 * conteos e ids, nunca importes ni personas), contadores {@code aportaya.aportes.reconciliacion_periodos.vueltas{resultado}},
 * {@code …recuperados} (eventos sin marca procesados ahora: cada uno es un periodo que habia quedado sin procesar),
 * {@code …rechazados} y el gauge {@code …ultimo_exito_epoch_segundos}.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class ReconciliacionDePeriodosAbiertos {

    private static final Logger LOG = LoggerFactory.getLogger(ReconciliacionDePeriodosAbiertos.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.aportes.reconciliacion_periodos";

    private final RelecturaDePeriodosAbiertosKafka relectura;
    private final CU21AbrirCuotaDelPeriodo abrir;
    private final Reloj reloj;
    private final Duration plazo;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter recuperados;
    private final Counter rechazados;
    private final AtomicLong ultimoExito = new AtomicLong();

    /** Lo que dejo una vuelta: cuantos eventos leyo, cuantos estaban sin procesar, cuantas cuotas nacieron, cuantos no cierran. */
    public record Vuelta(int leidos, int recuperados, int cuotasCreadas, int rechazados) {}

    public ReconciliacionDePeriodosAbiertos(
            RelecturaDePeriodosAbiertosKafka relectura,
            CU21AbrirCuotaDelPeriodo abrir,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${aportaya.aportes.trabajos.reconciliacion-periodos.plazo:PT2M}") Duration plazo) {
        this.relectura = relectura;
        this.abrir = abrir;
        this.reloj = reloj;
        this.plazo = plazo;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.recuperados = Counter.builder(METRICA + ".recuperados")
                .description("Eventos periodo_abierto que el listener no proceso y la reconciliacion si")
                .register(metricas);
        this.rechazados = Counter.builder(METRICA + ".rechazados")
                .description("Eventos periodo_abierto que no cierran")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.reconciliacion-periodos.cron:0 35 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-reconciliacion-periodos", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        MDC.put(CLAVE_TRAZA, UUID.randomUUID().toString());
        try {
            var v = reconciliar();
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info(
                    "R8-13 · reconciliacion de periodos abiertos OK: {} leidos, {} sin procesar recuperados, {} cuotas nuevas, {} rechazados",
                    v.leidos(),
                    v.recuperados(),
                    v.cuotasCreadas(),
                    v.rechazados());
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "R8-13 · la reconciliacion de periodos abiertos fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }

    /** Una vuelta: relee y procesa. Publico para poder dispararla sin esperar al cron. */
    public Vuelta reconciliar() {
        int leidos = 0;
        int recuperadosAhora = 0;
        int cuotas = 0;
        int rechazadosAhora = 0;
        for (ConsumerRecord<String, String> r : relectura.desdeElPrincipio(plazo)) {
            leidos++;
            try {
                var evento = ConsumidorDePeriodoAbiertoKafka.leer(r);
                var salida = abrir.procesar(evento);
                if (salida.resultado() == Resultado.GENERADA) {
                    recuperadosAhora++;
                    cuotas += salida.creadas();
                    LOG.info(
                            "R8-13 · periodo {} recuperado: evento {} sin procesar, {} cuota(s) nueva(s)",
                            evento.periodo().periodoId(),
                            evento.eventoId(),
                            salida.creadas());
                }
            } catch (RuntimeException noCierra) {
                rechazadosAhora++;
                LOG.warn(
                        "R8-13 · evento en {}@{} no se pudo procesar: {}",
                        r.partition(),
                        r.offset(),
                        noCierra.getClass().getSimpleName());
            }
        }
        recuperados.increment(recuperadosAhora);
        rechazados.increment(rechazadosAhora);
        return new Vuelta(leidos, recuperadosAhora, cuotas, rechazadosAhora);
    }
}
