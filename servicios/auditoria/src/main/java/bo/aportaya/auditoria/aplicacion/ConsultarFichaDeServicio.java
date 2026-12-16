package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.DisponibilidadDelServicio;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.dominio.SaludDeServicio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Sistemas › Servicios y SLO · the card of one service (L7, 2026-12-12): what the generated catalogue says about it,
 * its health now and over the SLO window (the very same {@link SaludDeServicios#consultar()} the list uses, so the card
 * and the row never disagree), and its most recent incidents.
 *
 * <p>No transaction here on purpose: the health probe goes to the network first, and only then the incidents are
 * read in their own short transaction ({@link IncidentesDelServicio}), the same order {@link SaludDeServicios} keeps.
 */
@Service
public class ConsultarFichaDeServicio {

    /** {@code salud} and {@code disponibilidad} are empty when the probe did not list the service or nothing was measured. */
    public record Ficha(
            CatalogoDeServiciosVigente.Servicio servicio,
            Optional<SaludDeServicio> salud,
            Optional<DisponibilidadDelServicio> disponibilidad,
            BigDecimal objetivoSlo,
            List<IncidenteOperativo> incidentes) {

        /** Empty when nothing was measured: an unmeasured SLO is neither met nor missed. */
        public Optional<BigDecimal> presupuestoRestante() {
            return disponibilidad.flatMap(d -> d.presupuestoRestante(objetivoSlo));
        }

        public Optional<Boolean> sloIncumplido() {
            return presupuestoRestante().map(p -> p.signum() < 0);
        }
    }

    private final CatalogoDeServiciosVigente catalogo;
    private final SaludDeServicios salud;
    private final IncidentesDelServicio incidentes;

    public ConsultarFichaDeServicio(
            CatalogoDeServiciosVigente catalogo, SaludDeServicios salud, IncidentesDelServicio incidentes) {
        this.catalogo = catalogo;
        this.salud = salud;
        this.incidentes = incidentes;
    }

    /** Empty when the id is not in the catalogue (404): nothing is probed or read for an unknown service. */
    public Optional<Ficha> de(String id, ContextoSesion ctx) {
        return catalogo.servicio(id).map(servicio -> {
            var ahora = salud.consultar();
            var suya = ahora.servicios().stream()
                    .filter(s -> s.servicio().equals(id))
                    .findFirst();
            return new Ficha(
                    servicio,
                    suya,
                    Optional.ofNullable(ahora.disponibilidad().get(id)),
                    ahora.objetivoSlo(),
                    incidentes.recientes(id, ctx));
        });
    }
}
