package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.PonerAlDiaElCupoDeRetiros;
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

/** El disparador de {@link PonerAlDiaElCupoDeRetiros}: una vez al arrancar, solo con el interruptor encendido, y dice cuantas. */
@Component
@ConditionalOnProperty(name = "aportaya.retiro.cupo.poner-al-dia-al-arrancar", havingValue = "true")
public class PuestaAlDiaDelCupoDeRetiros {

    private static final Logger LOG = LoggerFactory.getLogger(PuestaAlDiaDelCupoDeRetiros.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c119");
    private static final int POR_TRAMO = 50;

    private final PonerAlDiaElCupoDeRetiros cupos;

    public PuestaAlDiaDelCupoDeRetiros(PonerAlDiaElCupoDeRetiros cupos) {
        this.cupos = cupos;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        LOG.info("CU-40 · cupo de retiros puesto al dia en {} billetera(s)", correr());
    }

    public int correr() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        int total = 0;
        Optional<UUID> desde = Optional.empty();
        do {
            var tramo = cupos.tramo(desde, POR_TRAMO, ctx);
            total += tramo.cuentas();
            desde = tramo.ultima();
        } while (desde.isPresent());
        return total;
    }
}
