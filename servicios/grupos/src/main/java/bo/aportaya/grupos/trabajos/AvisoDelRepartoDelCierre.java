package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-215 · el disparador de {@link AvisarRepartoDelCierre}. Lo que falle en una vuelta lo toma la siguiente. */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class AvisoDelRepartoDelCierre {

    private static final Logger LOG = LoggerFactory.getLogger(AvisoDelRepartoDelCierre.class);
    private static final int TANDA = 50;

    private final AvisarRepartoDelCierre repartos;

    private final OffsetDateTime reemitirDesde;

    /**
     * {@code reemitir-desde}: vacio, no se vuelve a mandar nada. Con fecha, hora y zona ({@code 2026-12-28T10:00:00-04:00}), los
     * avisos con {@code sinNuevaEntrega} anteriores se mandan otra vez. Una sola, por el candado de {@link #correr}; repetirlos no mueve
     * plata. Mal escrita, el servicio no levanta.
     */
    public AvisoDelRepartoDelCierre(
            AvisarRepartoDelCierre repartos,
            @Value("${aportaya.grupos.trabajos.reparto-del-cierre.reemitir-desde:}") String reemitirDesde) {
        this.repartos = repartos;
        this.reemitirDesde =
                reemitirDesde.isBlank() ? AvisarRepartoDelCierre.NADA : OffsetDateTime.parse(reemitirDesde.strip());
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.reparto-del-cierre.cron:0 */10 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-reparto-del-cierre", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int avisados = repartos.avisar(
                    TANDA, reemitirDesde, new Traza(UUID.randomUUID().toString()));
            if (avisados > 0) {
                LOG.info("CU-215 · {} grupo(s) terminado(s) con su reparto avisado", avisados);
            }
            int sinDato = repartos.sinDatoDeEntrega(new Traza(UUID.randomUUID().toString()));
            if (sinDato > 0) {
                LOG.warn(
                        "CU-215 · {} grupo(s) terminado(s) sin repartir: falta de que entrega fue algun turno",
                        sinDato);
            }
            int sinSaber = repartos.sinSaberDeQuien(new Traza(UUID.randomUUID().toString()));
            if (sinSaber > 0) {
                LOG.warn(
                        "CU-215 · {} grupo(s) con un pago devuelto a alguien que se retiro: falta saber si ya habia cobrado (ALR-72)",
                        sinSaber);
            }
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "CU-215 · la vuelta del reparto fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
