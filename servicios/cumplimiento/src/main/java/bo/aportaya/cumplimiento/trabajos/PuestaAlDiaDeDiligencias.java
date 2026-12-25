package bo.aportaya.cumplimiento.trabajos;

import bo.aportaya.cumplimiento.aplicacion.RepublicarDiligencias;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * El disparador de {@link RepublicarDiligencias}: corre una vez al arrancar, solo con el interruptor encendido, y dice cuantas
 * publico. Como usarlo: docs/operacion/puesta-al-dia-diligencias.md.
 */
@Component
@ConditionalOnProperty(name = "cumplimiento.diligencias.republicar-al-arrancar", havingValue = "true")
public class PuestaAlDiaDeDiligencias {

    private static final Logger LOG = LoggerFactory.getLogger(PuestaAlDiaDeDiligencias.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final int POR_TRAMO = 200;

    private final RepublicarDiligencias republicar;

    public PuestaAlDiaDeDiligencias(RepublicarDiligencias republicar) {
        this.republicar = republicar;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        var total = correr();
        // Solo cuantas: quien tiene un caso abierto no se nombra en un log.
        LOG.info(
                "CU-02 · puesta al dia: {} diligencia(s) completas publicadas de nuevo; {} para resolver a mano",
                total.publicadas(),
                total.aMano());
    }

    public record Total(int publicadas, int aMano) {}

    public Total correr() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        int publicadas = 0;
        int aMano = 0;
        Optional<UUID> desde = Optional.empty();
        do {
            var tramo = republicar.tramo(desde, POR_TRAMO, ctx);
            publicadas += tramo.publicadas();
            aMano += tramo.aMano();
            desde = tramo.ultima();
        } while (desde.isPresent());
        return new Total(publicadas, aMano);
    }
}
