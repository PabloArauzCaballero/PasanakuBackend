package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-83 · el trabajador que despacha {@code cola_envio} (B-25: hasta ahora {@code CU83DespacharLote} no tenia quien
 * lo llamara). Recorre las particiones en orden de urgencia —lo obligatorio nunca espera a lo masivo— y toma una
 * tanda de cada una.
 *
 * <p>Una sola replica a la vez (ShedLock, ADR-018). Aunque corrieran dos, {@code FOR UPDATE SKIP LOCKED} y la
 * reserva de {@code bloqueada_hasta} impiden que el mismo envio salga dos veces. Apagado por omision: encenderlo es
 * una decision de despliegue, igual que conectar un proveedor real.
 *
 * <p>Cada particion, aislada (R9-07): si una vuelta de una particion falla, las demas salen igual. Y la vuelta entera
 * cabe en el candado (R9-09): se valida al arrancar que {@code 4 particiones × tanda × tiempo maximo del proveedor}
 * no supere {@link #CANDADO}, y que un lote ({@code tanda × tiempo maximo}) no supere la reserva.
 */
@Component
@ConditionalOnProperty(name = "aportaya.envios.despacho.habilitado", havingValue = "true")
public class DespachoDeLaCola {

    /** Las particiones de CU-83 (contrato: OBLIGATORIO, TRANSACCIONAL, COMERCIAL, MASIVO), de la mas urgente. */
    static final List<String> PARTICIONES = List.of("OBLIGATORIO", "TRANSACCIONAL", "COMERCIAL", "MASIVO");

    /** Cuanto puede durar una vuelta antes de que otra replica tome el candado. */
    static final String CANDADO = "PT5M";

    private static final Logger LOG = LoggerFactory.getLogger(DespachoDeLaCola.class);

    /** El nombre de la metrica de R9-10: cuantos envios no pudieron ni ir a cola muerta. Alertar si es mayor que 0. */
    static final String METRICA_ATASCADOS = "aportaya.notificaciones.envios_atascados";

    private final CU83DespacharLote despacho;
    private final int tanda;
    private final AtomicInteger atascados = new AtomicInteger();

    public DespachoDeLaCola(
            CU83DespacharLote despacho,
            @Value("${aportaya.envios.despacho.tanda}") int tanda,
            @Value("${aportaya.envios.tiempo-maximo-del-proveedor}") Duration tiempoMaximoDelProveedor,
            @Value("${aportaya.envios.reserva}") Duration reserva,
            MeterRegistry metricas) {
        Duration vuelta = tiempoMaximoDelProveedor.multipliedBy((long) PARTICIONES.size() * tanda);
        Duration lote = tiempoMaximoDelProveedor.multipliedBy(tanda);
        if (tanda < 1 || vuelta.compareTo(Duration.parse(CANDADO)) > 0 || lote.compareTo(reserva) > 0) {
            // Una vuelta que puede durar mas que el candado deja entrar a otra replica a mitad de camino: se falla
            // al arrancar (regla 90.3.4), no en produccion.
            throw new IllegalStateException("aportaya.envios.despacho.tanda=" + tanda + " con tiempo maximo "
                    + tiempoMaximoDelProveedor + ": la vuelta puede durar " + vuelta + " (candado " + CANDADO
                    + ") y el lote " + lote + " (reserva " + reserva + ")");
        }
        this.despacho = despacho;
        this.tanda = tanda;
        metricas.gauge(METRICA_ATASCADOS, atascados);
    }

    @Scheduled(fixedDelayString = "${aportaya.envios.despacho.intervalo}")
    @SchedulerLock(name = "notificaciones.cola-envio.despacho", lockAtMostFor = CANDADO)
    public void despachar() {
        // El despacho no lo pide una persona: corre como el sistema, con una traza propia por vuelta.
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        for (String particion : PARTICIONES) {
            try {
                despacho.ejecutar(new EntradaLote(particion, tanda), sistema);
            } catch (RuntimeException fallo) {
                // Una particion que falla (la base no contesta al tomar, por ejemplo) no le quita la vuelta a las
                // demas.
                LOG.warn("CU-83: la particion {} fallo en esta vuelta; siguen las demas", particion, fallo);
            }
        }
        // R9-10: un envio que ni la cola muerta acepta ya no se manda ni frena a nadie, pero no puede quedar mudo.
        try {
            int ahora = despacho.contarAtascados(sistema);
            atascados.set(ahora);
            if (ahora > 0) {
                LOG.error(
                        "CU-83: {} envio(s) atascados en cola_envio (superaron sus intentos y no entran en cola"
                                + " muerta); revisar la cola",
                        ahora);
            }
        } catch (RuntimeException sinConteo) {
            LOG.warn("CU-83: no se pudo contar los envios atascados en esta vuelta", sinConteo);
        }
    }
}
