package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.generado.tables.records.ReclamoEntregaRecord;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.ReclamoDeEntregaRepositorio;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que un reclamo de entrega abierto le cambia a su ticket (CU-162). Corre con el ticket ya bloqueado. */
@Component
public class ReclamoDelTicket {

    static final String ESPERANDO_CLIENTE = "ESPERANDO_CLIENTE";
    static final String EN_REVISION = "EN_REVISION";
    private static final Set<String> ABIERTO = Set.of(ESPERANDO_CLIENTE, EN_REVISION);

    private final ReclamoDeEntregaRepositorio reclamos;
    private final PlazosDelTicket plazos;

    public ReclamoDelTicket(ReclamoDeEntregaRepositorio reclamos, PlazosDelTicket plazos) {
        this.reclamos = reclamos;
        this.plazos = plazos;
    }

    static boolean abierto(ReclamoEntregaRecord r) {
        return ABIERTO.contains(r.getEstado());
    }

    /** El cliente contesto: desde ahora corre el plazo de soporte, no el suyo. */
    void contestado(DSLContext dsl, TicketAtencionRecord t, OffsetDateTime ahora) {
        reclamos.bloquearDelTicket(dsl, t.getId())
                .filter(r -> ESPERANDO_CLIENTE.equals(r.getEstado()))
                .ifPresent(r -> {
                    r.setEstado(EN_REVISION);
                    r.setRespondidoEn(ahora);
                    r.store();
                    // Lo que se propuso sin haberlo leido ya no vale: se vuelve a proponer.
                    reclamos.retirarPropuesta(dsl, r.getId());
                    plazos.fijar(t, ahora);
                });
    }

    /** Ni pausar, ni resolver, ni cerrar el ticket: esconderia un dinero retenido sin decision. */
    void exigirTerminado(DSLContext dsl, UUID ticket) {
        if (reclamos.bloquearDelTicket(dsl, ticket)
                .filter(ReclamoDelTicket::abierto)
                .isPresent()) {
            throw ErroresDeSoporte.reclamoSinResolver();
        }
    }
}
