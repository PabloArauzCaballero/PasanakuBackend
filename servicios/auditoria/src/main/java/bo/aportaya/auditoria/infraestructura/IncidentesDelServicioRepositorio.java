package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * The most recent operational incidents of one service, for its card in Sistemas › Servicios y SLO. Same columns and
 * same deterministic order as {@link IncidentesOperativosRepositorio} ({@code detectado_en desc, id}); the service is
 * matched by {@code sistema_afectado}, which is free text today (ambiguity A1 of the L7 plan), always as a bound
 * parameter, never interpolated.
 */
@Component
public class IncidentesDelServicioRepositorio {

    public List<IncidenteOperativo> recientes(DSLContext dsl, String servicio, int limite) {
        return dsl
                .fetch(
                        """
                        select id, codigo, titulo, severidad, sistema_afectado, estado, detectado_en, resuelto_en,
                               impacto_usuarios
                          from auditoria.incidente_operativo
                         where sistema_afectado = ?::text
                         order by detectado_en desc, id
                         limit ?
                        """,
                        servicio,
                        limite)
                .map(r -> new IncidenteOperativo(
                        r.get("id", UUID.class),
                        r.get("codigo", String.class),
                        r.get("titulo", String.class),
                        r.get("severidad", String.class),
                        r.get("sistema_afectado", String.class),
                        r.get("estado", String.class),
                        r.get("detectado_en", OffsetDateTime.class),
                        Optional.ofNullable(r.get("resuelto_en", OffsetDateTime.class)),
                        r.get("impacto_usuarios", Integer.class)));
    }
}
