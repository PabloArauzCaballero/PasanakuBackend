package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Constancia;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Orden;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Pedido;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El reenvio de una orden rechazada, guardado en la propia orden (R-DES-11). Las condiciones van en el {@code UPDATE}
 * (regla 96.3.2): si otra persona gano la carrera o el banco informo un pago, no cambia ninguna fila.
 */
@Component
public class ReenvioRepositorio {

    private static final String COLUMNAS =
            """
            SELECT id, estado, creada_en, proveedor_id, referencia_proveedor IS NOT NULL AS pago_informado,
                   constancia_referencia, constancia_fecha, constancia_cargada_por, constancia_cargada_en,
                   reenvio_pedido, reenvio_pedido_por, reenvio_pedido_en, reenvio_aprobado_por, reenvio_orden
              FROM entregas.orden_desembolso
             WHERE entrega_id = ?
             ORDER BY creada_en, id
            """;

    public Optional<UUID> entregaDe(DSLContext dsl, UUID ordenId) {
        return dsl.fetchOptional("SELECT entrega_id FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .map(r -> r.get(0, UUID.class));
    }

    public List<Orden> ordenes(DSLContext dsl, UUID entregaId) {
        return dsl.resultQuery(COLUMNAS, entregaId).fetch(ReenvioRepositorio::mapear);
    }

    /** Con candado: dos pedidos o dos aprobaciones, y el aviso tardio del banco, se ponen en fila. */
    public List<Orden> bloquear(DSLContext dsl, UUID entregaId) {
        return dsl.resultQuery(COLUMNAS + " FOR UPDATE", entregaId).fetch(ReenvioRepositorio::mapear);
    }

    /**
     * El banco aviso algo de una orden de esta entrega: una devolucion (anotada en la orden o en una incidencia, este como
     * este: cerrarla no deshace que la plata se movio), o una incidencia abierta que nombra la orden. No todos esos avisos
     * dejan {@code referencia_proveedor} (una devolucion sobre una orden rechazada no la escribe). Se
     * llama en una sentencia aparte, DESPUES de {@link #bloquear}: con el candado tomado, ve lo que confirmo quien lo tenia
     * antes.
     */
    public boolean hayAvisoSinConciliar(DSLContext dsl, UUID entregaId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (
                                 SELECT 1 FROM entregas.orden_desembolso o
                                  WHERE o.entrega_id = ?
                                    AND (o.devolucion_ref IS NOT NULL OR o.devuelta_en IS NOT NULL))
                            OR EXISTS (
                                 SELECT 1
                                   FROM entregas.incidencia_entrega i, jsonb_array_elements(i.evidencias) AS e(dato)
                                  WHERE i.entrega_id = ?
                                    AND e.dato->>'hecho' IN ('DEVOLUCION', 'DEVOLUCION_DE_OTRO_IMPORTE',
                                                             'DEVOLUCION_SIN_REFERENCIA_VALIDA'))
                            OR EXISTS (
                                 SELECT 1
                                   FROM entregas.orden_desembolso o
                                   JOIN entregas.incidencia_entrega i
                                     ON i.evidencias @> jsonb_build_array(jsonb_build_object('ordenId', o.id::text))
                                  WHERE o.entrega_id = ? AND i.entrega_id = o.entrega_id
                                    AND i.estado IN ('ABIERTA', 'EN_GESTION', 'ESCALADA'))
                        """,
                        entregaId,
                        entregaId,
                        entregaId)
                .get(0, Boolean.class);
    }

    /**
     * Los codigos con los que el banco rechazo ordenes de esta entrega hacia esa misma cuenta (por su hash: la misma cuenta
     * vuelta a registrar cuenta como la misma). Vacia: a esa cuenta no se le rechazo nada. Sin codigo: elemento nulo.
     */
    public List<String> rechazosDeEsaCuenta(DSLContext dsl, UUID entregaId, String hash) {
        return dsl.resultQuery(
                        """
                        SELECT i.codigo_error
                          FROM entregas.orden_desembolso o
                          JOIN entregas.cuenta_bancaria_beneficiario c ON c.id = o.cuenta_destino_id
                          LEFT JOIN entregas.intento_desembolso i ON i.orden_desembolso_id = o.id
                         WHERE o.entrega_id = ? AND o.estado = 'RECHAZADA' AND c.hash_numero_cuenta = ?
                        """,
                        entregaId,
                        hash)
                .fetch(r -> r.get(0, String.class));
    }

    public boolean documentar(
            DSLContext dsl, UUID ordenId, String referencia, LocalDate fecha, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET constancia_referencia = ?, constancia_fecha = ?::date, constancia_cargada_por = ?,
                               constancia_cargada_en = ?::timestamptz
                         WHERE id = ? AND estado = 'RECHAZADA' AND reenvio_aprobado_por IS NULL
                        """,
                        referencia,
                        fecha.toString(),
                        quien,
                        ahora,
                        ordenId)
                == 1;
    }

    public boolean pedir(DSLContext dsl, UUID ordenId, UUID pedidoId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET reenvio_pedido = ?, reenvio_pedido_por = ?, reenvio_pedido_en = ?::timestamptz
                         WHERE id = ? AND estado = 'RECHAZADA' AND reenvio_aprobado_por IS NULL
                           AND constancia_referencia IS NOT NULL
                        """,
                        pedidoId,
                        quien,
                        ahora,
                        ordenId)
                == 1;
    }

    /** El pedido queda aprobado con su orden nueva, solo si sigue siendo el que se miro y aprueba otra persona. */
    public boolean aprobar(
            DSLContext dsl, UUID ordenId, UUID pedidoId, UUID quien, UUID ordenNueva, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET reenvio_aprobado_por = ?, reenvio_aprobado_en = ?::timestamptz, reenvio_orden = ?
                         WHERE id = ? AND estado = 'RECHAZADA' AND reenvio_pedido = ? AND reenvio_aprobado_por IS NULL
                           AND referencia_proveedor IS NULL
                           AND reenvio_pedido_por <> ? AND constancia_cargada_por <> ?
                        """,
                        quien,
                        ahora,
                        ordenNueva,
                        ordenId,
                        pedidoId,
                        quien,
                        quien)
                == 1;
    }

    /** {@code comun.bitacora_evento} (solo altas): quien pidio o aprobo y sobre que orden. Sin la referencia del banco. */
    public void bitacora(
            DSLContext dsl,
            UUID ordenId,
            String accion,
            UUID quien,
            String rol,
            UUID correlacion,
            String motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "orden_desembolso")
                .set(DSL.field("entidad_id", UUID.class), ordenId)
                .set(DSL.field("accion", String.class), accion)
                .set(DSL.field("actor_usuario_id", UUID.class), quien)
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "PANEL_ADMIN")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("campos_modificados", String.class), "reenvio")
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    private static Orden mapear(org.jooq.Record r) {
        String referencia = r.get("constancia_referencia", String.class);
        UUID pedido = r.get("reenvio_pedido", UUID.class);
        return new Orden(
                r.get("id", UUID.class),
                r.get("estado", String.class),
                r.get("creada_en", OffsetDateTime.class),
                r.get("proveedor_id", UUID.class),
                r.get("pago_informado", Boolean.class),
                referencia == null
                        ? null
                        : new Constancia(
                                referencia,
                                r.get("constancia_fecha", LocalDate.class),
                                r.get("constancia_cargada_por", UUID.class),
                                r.get("constancia_cargada_en", OffsetDateTime.class)),
                pedido == null
                        ? null
                        : new Pedido(
                                pedido,
                                r.get("reenvio_pedido_por", UUID.class),
                                r.get("reenvio_pedido_en", OffsetDateTime.class)),
                r.get("reenvio_aprobado_por", UUID.class),
                r.get("reenvio_orden", UUID.class));
    }
}
