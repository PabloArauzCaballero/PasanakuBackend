package bo.aportaya.aportes.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los pagos cuya cuota se devolvio al terminar el grupo (R-BIL-51) y los reembolsos que por eso no van a salir. */
@Component
public class CierreDeAportesRepositorio {

    /**
     * Marca durable (append-only, en {@code aportes.evento_consumido} con {@code id_evento = pagoId}), como la de R8-27: ningun
     * reembolso de ese pago se puede ejecutar.
     */
    public static final String MARCA_PAGO_CERRADO = "aportes.aportes-cerrados.pago-devuelto";

    /** Ademas de cerrado: su devolucion quedo pendiente (CU-245), no vuelve con el reparto. */
    public static final String MARCA_PAGO_EN_RESTITUCION = "aportes.aportes-cerrados.pago-en-restitucion";

    public static boolean estaEnRestitucion(DSLContext dsl, UUID pagoId) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM aportes.evento_consumido WHERE id_evento = ? AND consumidor = ?)",
                        pagoId,
                        MARCA_PAGO_EN_RESTITUCION)
                .get(0, Boolean.class);
    }

    public static boolean estaCerrado(DSLContext dsl, UUID pagoId) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM aportes.evento_consumido WHERE id_evento = ? AND consumidor = ?)",
                        pagoId,
                        MARCA_PAGO_CERRADO)
                .get(0, Boolean.class);
    }

    /** Si esa persona aprobo el reembolso y sigue en pie; no, si despues se deshizo (R-BIL-30). */
    public static boolean sigueAprobadoPor(DSLContext dsl, UUID reembolsoId, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso e
                                        WHERE e.reembolso_id = ? AND e.estado_nuevo IN ('APROBADO', 'EJECUTADO')
                                          AND e.ejecutado_por = ?)
                           AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_reembolso d
                                            WHERE d.reembolso_id = ? AND d.estado_nuevo = 'RECHAZADO')
                        """,
                        reembolsoId,
                        usuarioId,
                        reembolsoId)
                .get(0, Boolean.class);
    }

    /** Los reembolsos de ese pago que hoy estan en ese estado. Se llama con el candado de la obligacion. */
    public List<UUID> enEstado(DSLContext dsl, UUID pagoId, String estado) {
        return dsl.fetch(
                        """
                        SELECT r.id FROM aportes.reembolso r
                         WHERE r.pago_id = ?
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                          WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        r.estado) = ?
                         ORDER BY r.id
                        """,
                        pagoId,
                        estado)
                .map(f -> f.get(0, UUID.class));
    }

    /** El libro confirmo: de {@code APROBADO} a {@code EJECUTADO}. {@code false} si ya no estaba aprobado. */
    public boolean confirmar(DSLContext dsl, UUID reembolsoId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_reembolso
                            (id, reembolso_id, estado_anterior, estado_nuevo, ejecutado_por, fecha_hora)
                        SELECT gen_random_uuid(), r.id, 'APROBADO', 'EJECUTADO', NULL, ?::timestamptz
                          FROM aportes.reembolso r
                         WHERE r.id = ?
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                          WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        r.estado) = 'APROBADO'
                        ON CONFLICT (reembolso_id, estado_anterior) DO NOTHING
                        """,
                        ahora,
                        reembolsoId)
                == 1;
    }

    /** Pasa a {@code RECHAZADO} por el sistema y dice por que, si sigue en {@code desde}. {@code false} si ya habia cambiado. */
    public boolean rechazar(DSLContext dsl, UUID reembolsoId, String desde, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_reembolso
                            (id, reembolso_id, estado_anterior, estado_nuevo, ejecutado_por, fecha_hora, motivo)
                        SELECT gen_random_uuid(), r.id, ?, 'RECHAZADO', NULL, ?::timestamptz, ?
                          FROM aportes.reembolso r
                         WHERE r.id = ?
                           AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                          WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                                        r.estado) = ?
                        ON CONFLICT (reembolso_id, estado_anterior) DO NOTHING
                        """,
                        desde,
                        ahora,
                        motivo,
                        reembolsoId,
                        desde)
                == 1;
    }

    /** La cuota espera al menos {@code pagado}. No toca la version: va antes de {@code acreditar}, en la misma transaccion. */
    public void reponerLoEsperado(DSLContext dsl, UUID obligacionId, bo.aportaya.plataforma.dominio.Dinero pagado) {
        dsl.execute(
                "UPDATE aportes.obligacion_aporte SET monto_esperado = ? WHERE id = ? AND monto_esperado < ?",
                pagado.monto(),
                obligacionId,
                pagado.monto());
    }
}
