package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Cuantas personas se cree que afecto un incidente, a lo largo del tiempo. Solo se agregan (R-SEG-21). */
@Component
public class EstimacionesRepositorio {

    /** Las que se muestran: las mas nuevas. */
    private static final int CUANTAS_SE_MUESTRAN = 50;

    public int declarados(DSLContext dsl, UUID incidenteId) {
        return dsl.fetchOne("SELECT cumplimiento.fn_seg_afectados_declarados(?)", incidenteId)
                .get(0, Integer.class);
    }

    /** {@code APLICADA} si vale desde ya, {@code PEDIDA} si la tiene que confirmar otra persona. */
    public void agregar(
            DSLContext dsl,
            UUID incidenteId,
            int anterior,
            int cantidad,
            String motivo,
            String estado,
            UUID quien,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.estimacion_afectados_incidente
                    (id, incidente_seguridad_id, numero, anterior, cantidad, motivo, estado, pedida_por, pedida_en)
                SELECT gen_random_uuid(), ?, coalesce(max(numero), 0) + 1, ?, ?, ?, ?, ?, ?::timestamptz
                  FROM cumplimiento.estimacion_afectados_incidente WHERE incidente_seguridad_id = ?""",
                incidenteId,
                anterior,
                cantidad,
                motivo,
                estado,
                quien,
                ahora,
                incidenteId);
    }

    public List<EstimacionDeAfectados> ultimas(DSLContext dsl, UUID incidenteId) {
        return dsl.fetch(
                        """
                        SELECT id, anterior, cantidad, motivo, estado, pedida_por, pedida_en
                          FROM cumplimiento.estimacion_afectados_incidente
                         WHERE incidente_seguridad_id = ? ORDER BY numero DESC LIMIT ?""",
                        incidenteId,
                        CUANTAS_SE_MUESTRAN)
                .map(f -> new EstimacionDeAfectados(
                        f.get("id", UUID.class),
                        f.get("anterior", Integer.class),
                        f.get("cantidad", Integer.class),
                        f.get("motivo", String.class),
                        f.get("estado", String.class),
                        f.get("pedida_por", UUID.class),
                        f.get("pedida_en", OffsetDateTime.class)));
    }

    public void resolver(DSLContext dsl, UUID estimacionId, String estado, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE cumplimiento.estimacion_afectados_incidente
                   SET estado = ?, resuelta_por = ?, resuelta_en = ?::timestamptz
                 WHERE id = ? AND estado = 'PEDIDA'""",
                estado,
                quien,
                ahora,
                estimacionId);
    }
}
