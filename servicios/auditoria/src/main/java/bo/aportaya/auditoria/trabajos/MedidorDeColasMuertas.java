package bo.aportaya.auditoria.trabajos;

import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * ALR-83 · cuantos mensajes siguen sin atender en cada cola muerta, contados en el propio broker: un despliegue no lo pone en
 * cero y sube en cuanto cae uno. Si la lectura falla se conserva la anterior; si viene recortada, ningun topico baja.
 */
@Component
public class MedidorDeColasMuertas {

    static final String METRICA = "aportaya.kafka.cola_muerta.pendientes";

    private static final Logger LOG = LoggerFactory.getLogger(MedidorDeColasMuertas.class);

    private final ObjectProvider<LectorDeColasMuertas> lector;
    private final MultiGauge pendientes;
    private Map<String, Long> anterior = Map.of();

    public MedidorDeColasMuertas(ObjectProvider<LectorDeColasMuertas> lector, MeterRegistry metricas) {
        this.lector = lector;
        this.pendientes = MultiGauge.builder(METRICA).register(metricas);
    }

    @Scheduled(fixedDelayString = "${auditoria.colas-muertas.medicion:PT5M}")
    public void medir() {
        var bandeja = lector.getIfAvailable();
        if (bandeja == null) {
            return;
        }
        try {
            var leida = bandeja.bandeja();
            var porTopico = leida.mensajes().stream()
                    .collect(Collectors.groupingBy(m -> m.topico(), HashMap::new, Collectors.counting()));
            if (leida.recortada()) {
                // No se miro todo: lo que no aparece puede seguir pendiente, y bajar la medida daria ALR-83 por
                // resuelta.
                anterior.forEach((topico, cantidad) -> porTopico.merge(topico, cantidad, Math::max));
            }
            anterior = porTopico;
            pendientes.register(
                    porTopico.entrySet().stream()
                            .map(e -> MultiGauge.Row.of(Tags.of("topico", e.getKey()), e.getValue()))
                            .collect(Collectors.toList()),
                    true);
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "ALR-83 · no se pudo medir las colas muertas: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
