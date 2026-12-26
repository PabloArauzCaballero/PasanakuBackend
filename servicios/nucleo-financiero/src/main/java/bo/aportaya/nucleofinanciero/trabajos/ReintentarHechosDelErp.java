package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.EnEspera;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Vuelve a intentar los hechos del ERP en espera (R-CTB-23). Recorre todos: uno que no se puede no tapa a los que siguen. Dos
 * replicas a la vez no duplican: cada documento se asienta con su candado y la base admite un solo asiento.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ReintentarHechosDelErp {

    private static final Logger LOG = LoggerFactory.getLogger(ReintentarHechosDelErp.class);
    private static final int POR_PAGINA = 200;
    private static final UUID ANTES_DE_TODOS = new UUID(0, 0);

    private final AsentarHechosDelErp hechos;

    public ReintentarHechosDelErp(AsentarHechosDelErp hechos) {
        this.hechos = hechos;
    }

    @Scheduled(cron = "${aportaya.contabilidad.hechos-del-erp.cron}", zone = "America/La_Paz")
    public void correr() {
        Map<String, Integer> motivos = new TreeMap<>();
        OffsetDateTime desde = OffsetDateTime.of(1970, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        UUID id = ANTES_DE_TODOS;
        List<EnEspera> pagina;
        do {
            pagina = hechos.enEspera(desde, id, POR_PAGINA);
            for (EnEspera h : pagina) {
                try {
                    hechos.asentar(h.origen(), h.origenId());
                } catch (RuntimeException sigue) {
                    motivos.merge(String.valueOf(sigue.getMessage()), 1, Integer::sum);
                }
                desde = h.recibidoEn();
                id = h.id();
            }
        } while (pagina.size() == POR_PAGINA);
        motivos.forEach((motivo, cuantos) -> LOG.warn("{} hechos del ERP sin asentar. {}", cuantos, motivo));
    }
}
