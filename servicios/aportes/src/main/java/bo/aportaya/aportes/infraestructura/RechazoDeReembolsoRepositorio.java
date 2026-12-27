package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.aplicacion.CasoDeOrigen;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-19 · la otra salida de un reembolso pedido (R-BIL-56): queda en su historial, con quien y por que. */
@Component
public class RechazoDeReembolsoRepositorio {

    /** {@code uq_historial_estado_reembolso_salida} decide la carrera con quien lo aprueba: de SOLICITADO se sale una vez. */
    public boolean rechazar(DSLContext dsl, UUID reembolsoId, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_reembolso
                            (id, reembolso_id, estado_anterior, estado_nuevo, ejecutado_por, fecha_hora, motivo)
                        SELECT gen_random_uuid(), r.id, 'SOLICITADO', 'RECHAZADO', ?, ?::timestamptz, ?
                          FROM aportes.reembolso r
                         WHERE r.id = ? AND r.estado = 'SOLICITADO'
                        ON CONFLICT (reembolso_id, estado_anterior) DO NOTHING
                        """,
                        quien,
                        ahora,
                        motivo,
                        reembolsoId)
                == 1;
    }

    /** El caso desde el que se pidio (R-BIL-58) y el motivo codificado; vacio si no vino de ningun caso. */
    public Optional<ConCaso> casoDe(DSLContext dsl, UUID reembolsoId) {
        return dsl
                .fetchOptional(
                        "SELECT origen_clase, origen_id, motivo FROM aportes.reembolso WHERE id = ? AND origen_id IS NOT NULL",
                        reembolsoId)
                .map(f -> new ConCaso(
                        new CasoDeOrigen.Origen(f.get("origen_clase", String.class), f.get("origen_id", UUID.class)),
                        f.get("motivo", String.class)));
    }

    public record ConCaso(CasoDeOrigen.Origen origen, String motivo) {}

    /** Si ya lo rechazo esa misma persona: es el mismo pedido otra vez. */
    public boolean loRechazo(DSLContext dsl, UUID reembolsoId, UUID quien) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                """
                SELECT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso
                                WHERE reembolso_id = ? AND estado_nuevo = 'RECHAZADO' AND ejecutado_por = ?)""",
                reembolsoId,
                quien));
    }
}
