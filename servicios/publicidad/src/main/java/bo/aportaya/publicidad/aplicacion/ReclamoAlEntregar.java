package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que un reclamo de entrega abierto (CU-162) le cambia a confirmar y a cancelar, con la compra ya bloqueada. */
@Component
public class ReclamoAlEntregar {

    private final ReclamoDeEntregaRepositorio reclamos;
    private final EventosDelReclamo eventos;

    public ReclamoAlEntregar(ReclamoDeEntregaRepositorio reclamos, EventosDelReclamo eventos) {
        this.reclamos = reclamos;
        this.eventos = eventos;
    }

    static boolean abierto(DSLContext dsl, UUID compraId) {
        return new ReclamoDeEntregaRepositorio()
                .ver(dsl, compraId)
                .filter(r -> r.responderHasta().isPresent() && r.terminadoEn().isEmpty())
                .isPresent();
    }

    /** El codigo cierra el reclamo sin decision. Con una decision ya tomada no se entrega por otro camino. */
    void alEntregar(DSLContext dsl, Compra compra, OffsetDateTime ahora, ContextoSesion ctx) {
        reclamos.ver(dsl, compra.id()).filter(r -> r.terminadoEn().isEmpty()).ifPresent(r -> {
            if (r.decision().isPresent()) {
                throw CU162ReclamoDeEntrega.yaNoAdmite();
            }
            if (reclamos.terminar(dsl, compra.id(), ahora)) {
                eventos.cerradoPorEntrega(dsl, compra, r, ctx);
            }
        });
    }
}
