package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code tarea_de_reclamo} (R-CON-09): lo que deja pendiente en un reclamo una devolucion rechazada. */
@Component
public class TareaDeReclamoRepositorio {

    /** {@code uq_tarea_de_reclamo_origen} decide: la misma devolucion no deja dos. {@code false} si ya estaba. */
    public boolean crear(DSLContext dsl, Nueva t) {
        return dsl.execute(
                        """
                        INSERT INTO cumplimiento.tarea_de_reclamo
                            (id, reclamo_id, origen_clase, origen_id, motivo, retirada, rechazada_por, rechazada_en, vence_en, estado)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, 'PENDIENTE')
                        ON CONFLICT (origen_clase, origen_id) DO NOTHING
                        """,
                        t.reclamoId(),
                        t.origenClase(),
                        t.origenId(),
                        t.motivo(),
                        t.retirada(),
                        t.rechazadaPor(),
                        t.rechazadaEn(),
                        t.venceEn())
                == 1;
    }

    public record Nueva(
            UUID reclamoId,
            String origenClase,
            UUID origenId,
            String motivo,
            boolean retirada,
            UUID rechazadaPor,
            OffsetDateTime rechazadaEn,
            OffsetDateTime venceEn) {}
}
