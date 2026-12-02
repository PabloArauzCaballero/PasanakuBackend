package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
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
 */
@Component
@ConditionalOnProperty(name = "aportaya.envios.despacho.habilitado", havingValue = "true")
public class DespachoDeLaCola {

    /** Las particiones de CU-83 (contrato: OBLIGATORIO, TRANSACCIONAL, COMERCIAL, MASIVO), de la mas urgente. */
    static final List<String> PARTICIONES = List.of("OBLIGATORIO", "TRANSACCIONAL", "COMERCIAL", "MASIVO");

    private final CU83DespacharLote despacho;
    private final int tanda;

    public DespachoDeLaCola(CU83DespacharLote despacho, @Value("${aportaya.envios.despacho.tanda}") int tanda) {
        this.despacho = despacho;
        this.tanda = tanda;
    }

    @Scheduled(fixedDelayString = "${aportaya.envios.despacho.intervalo}")
    @SchedulerLock(name = "notificaciones.cola-envio.despacho", lockAtMostFor = "PT5M")
    public void despachar() {
        // El despacho no lo pide una persona: corre como el sistema, con una traza propia por vuelta.
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        for (String particion : PARTICIONES) {
            despacho.ejecutar(new EntradaLote(particion, tanda), sistema);
        }
    }
}
