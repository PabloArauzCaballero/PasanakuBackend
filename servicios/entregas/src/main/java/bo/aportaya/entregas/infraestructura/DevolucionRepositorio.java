package bo.aportaya.entregas.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Los datos de la devolucion en {@code orden_desembolso} (R-DES-10): van con el estado y solo con el. */
@Component
public class DevolucionRepositorio {

    public static final String DEVUELTA = "DEVUELTA_POR_BANCO";

    /** El banco devolvio la plata de la orden. La precondicion va en la escritura: solo desde donde se leyo. */
    public boolean devolver(
            DSLContext dsl, UUID id, String estadoLeido, String referencia, String motivo, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("entregas", "orden_desembolso")))
                        .set(DSL.field("estado", String.class), DEVUELTA)
                        .set(DSL.field("devuelta_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("devolucion_ref", String.class), referencia)
                        .set(DSL.field("motivo_devolucion", String.class), motivo)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq(estadoLeido))
                        .execute()
                == 1;
    }

    /**
     * Condicion 304 · la entrega se queda con cuando y cuanto se pago, copiado de su orden ya ACREDITADA (nunca de lo
     * prometido) y en la misma moneda. No pisa una fecha guardada.
     */
    public boolean guardarPagoEnLaEntrega(DSLContext dsl, UUID ordenId) {
        return dsl.execute(
                        """
                        UPDATE entregas.entrega_fondo e
                           SET fecha_entrega = o.acreditada_en, monto_efectivamente_entregado = o.monto
                          FROM entregas.orden_desembolso o
                         WHERE o.id = ? AND o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.moneda = e.moneda
                           AND e.estado = 'ENTREGADA' AND e.fecha_entrega IS NULL""",
                        ordenId)
                == 1;
    }

    /**
     * La entrega deja de decir cuando y cuanto se pago (condicion 304): esa plata volvio, y el pago nuevo escribe lo suyo. Lo que
     * paso queda en la orden devuelta. Va con la entrega ya fuera de {@code ENTREGADA} y en la misma transaccion.
     */
    public boolean quitarElPagoDeLaEntrega(DSLContext dsl, UUID entregaId) {
        return dsl.execute(
                        """
                        UPDATE entregas.entrega_fondo SET fecha_entrega = NULL, monto_efectivamente_entregado = ?
                         WHERE id = ? AND estado = 'AUTORIZADA'""",
                        java.math.BigDecimal.ZERO,
                        entregaId)
                == 1;
    }

    /** La referencia con que el banco devolvio esa orden; vacio si no la devolvio. */
    public Optional<String> referenciaDeDevolucion(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("devolucion_ref", String.class))
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("id", UUID.class).eq(id))
                .and(DSL.field("devolucion_ref").isNotNull())
                .fetchOptional(DSL.field("devolucion_ref", String.class));
    }

    /** ¿El banco ya devolvio una orden de esa entrega hecha a esa cuenta, por uno de esos motivos? */
    public boolean devueltaDeEsaCuenta(DSLContext dsl, UUID entregaId, UUID cuentaId, Collection<String> motivos) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("entregas", "orden_desembolso")))
                .where(DSL.field("entrega_id", UUID.class).eq(entregaId))
                .and(DSL.field("cuenta_destino_id", UUID.class).eq(cuentaId))
                .and(DSL.field("estado", String.class).eq(DEVUELTA))
                .and(DSL.field("motivo_devolucion", String.class).in(motivos)));
    }

    /**
     * Que pago de su entrega es esa orden: 1 el primero, 2 el que sale despues de una devolucion. Los avisos viajan por temas
     * distintos y sin orden entre si; con el numero, quien los recibe distingue un pago nuevo de uno repetido.
     */
    public int numeroDePago(DSLContext dsl, UUID entregaId, UUID ordenId) {
        return 1
                + dsl.fetchCount(
                        DSL.table(DSL.name("entregas", "orden_desembolso")),
                        DSL.field("entrega_id", UUID.class).eq(entregaId),
                        DSL.field("id", UUID.class).ne(ordenId),
                        DSL.field("estado", String.class).eq(DEVUELTA),
                        DSL.field("acreditada_en").isNotNull());
    }

    /**
     * R-DES-10 · se libera solo cuando cada pago hecho o posible tiene su devolucion: cuantos quedan sin la suya, contando ya la de
     * {@code devolucion} (null: solo las anotadas). La cuenta es de la base, la misma que usa el disparador.
     */
    public int pagosSinDevolver(DSLContext dsl, UUID ordenId, String devolucion) {
        return dsl.fetchSingle("SELECT entregas.fn_des_pagos_sin_devolver(?, ?)", ordenId, devolucion)
                .get(0, Integer.class);
    }

    /** ¿Ese hecho, con esa referencia, ya tiene su incidencia? Una por aviso, aunque se repita o ya este resuelta. */
    public boolean yaAnotada(DSLContext dsl, UUID ordenId, String referencia, Hecho hecho) {
        return dsl.fetchSingle(
                        """
                        SELECT EXISTS (SELECT 1 FROM entregas.incidencia_entrega WHERE evidencias @> jsonb_build_array(
                               jsonb_build_object('ordenId', ?::text, 'referenciaProveedor', ?::text, 'hecho', ?::text)))""",
                        ordenId.toString(),
                        referencia,
                        hecho.name())
                .get(0, Boolean.class);
    }

    /**
     * R10-37 · ¿ese pago, con esa referencia, ya tiene su incidencia de ese tipo? Una devolucion con la misma referencia es otro
     * hecho, y el mismo pago por otro importe tambien (vale tambien para una cancelacion que lo contradice). Una incidencia que
     * no dice su hecho es de antes: lo dice su tipo.
     */
    public boolean pagoAnotado(DSLContext dsl, UUID ordenId, String tipo, String referencia, boolean otroImporte) {
        boolean sinDecirlo = otroImporte == RetencionDeOrdenRepositorio.TIPO_MONTO.equals(tipo);
        return dsl.fetchSingle(
                        """
                        SELECT EXISTS (SELECT 1 FROM entregas.incidencia_entrega
                         WHERE tipo = ? AND evidencias @> jsonb_build_array(
                               jsonb_build_object('ordenId', ?::text, 'referenciaProveedor', ?::text))
                           AND (evidencias @> jsonb_build_array(jsonb_build_object('hecho', ?::text))
                             OR (? AND NOT jsonb_path_exists(evidencias, '$[*].hecho'))))""",
                        tipo,
                        ordenId.toString(),
                        referencia,
                        (otroImporte ? Hecho.PAGO_DE_OTRO_IMPORTE : Hecho.PAGO).name(),
                        sinDecirlo)
                .get(0, Boolean.class);
    }

    /**
     * ¿El banco ya uso esa referencia de devolucion en otra orden, aplicada o por conciliar? Toma la referencia: dos ordenes que la
     * reciben a la vez se ponen en fila, y la segunda lo ve.
     */
    public boolean usadaEnOtraOrden(DSLContext dsl, UUID ordenId, String referencia) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('entregas.devolucion:' || ?::text, 0))", referencia);
        return dsl.fetchSingle(
                        """
                        SELECT EXISTS (SELECT 1 FROM entregas.orden_desembolso WHERE devolucion_ref = ? AND id <> ?)
                            OR EXISTS (SELECT 1 FROM entregas.incidencia_entrega
                                        WHERE (evidencias @> jsonb_build_array(jsonb_build_object('referenciaProveedor', ?::text, 'hecho', 'DEVOLUCION'))
                                            OR evidencias @> jsonb_build_array(jsonb_build_object('referenciaProveedor', ?::text, 'hecho', 'DEVOLUCION_DE_OTRO_IMPORTE')))
                                          AND NOT evidencias @> jsonb_build_array(jsonb_build_object('ordenId', ?::text)))""",
                        referencia,
                        ordenId,
                        referencia,
                        referencia,
                        ordenId.toString())
                .get(0, Boolean.class);
    }

    /** Una devolucion por conciliar: su referencia y por que volvio, en un codigo nuestro. */
    public record Anotada(String referencia, String motivo) {}

    /** Las devoluciones de esa orden, por su importe, que quedaron por conciliar; la primera que llego, primero. */
    public List<Anotada> porConciliar(DSLContext dsl, UUID ordenId) {
        return dsl.fetch(
                        """
                        SELECT evidencias -> 0 ->> 'referenciaProveedor' AS referencia, evidencias -> 0 ->> 'motivo' AS motivo
                          FROM entregas.incidencia_entrega
                         WHERE evidencias @> jsonb_build_array(jsonb_build_object('ordenId', ?::text, 'hecho', 'DEVOLUCION'))
                         ORDER BY abierta_en, id""",
                        ordenId.toString())
                .map(f -> new Anotada(f.get("referencia", String.class), f.get("motivo", String.class)));
    }

    /** Con el motivo, en un codigo nuestro: hace falta si la devolucion se aplica mas tarde. */
    public void decirQueFue(DSLContext dsl, UUID incidenciaId, Hecho hecho, String motivo) {
        decirQueFue(dsl, incidenciaId, hecho);
        dsl.execute(
                "UPDATE entregas.incidencia_entrega SET evidencias = jsonb_set(evidencias, '{0,motivo}', to_jsonb(?::text)) WHERE id = ?",
                motivo,
                incidenciaId);
    }

    /** La incidencia recien abierta dice que hecho la causo: es lo que cuenta {@link #pagosSinDevolver}. */
    public void decirQueFue(DSLContext dsl, UUID incidenciaId, Hecho hecho) {
        dsl.execute(
                "UPDATE entregas.incidencia_entrega SET evidencias = jsonb_set(evidencias, '{0,hecho}', to_jsonb(?::text)) WHERE id = ?",
                hecho.name(),
                incidenciaId);
    }

    /**
     * Cada pago de la orden ya tiene su devolucion: lo que estaba abierto por esos pagos y esas devoluciones queda resuelto. Lo que
     * volvio por otro importe, o una cancelacion que contradice al pago, no: lo cierra una persona.
     */
    public void resolverIncidencias(DSLContext dsl, UUID ordenId, String resolucion, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE entregas.incidencia_entrega SET estado = 'RESUELTA', resolucion = ?, resuelta_en = ?::timestamptz
                 WHERE estado IN ('ABIERTA', 'EN_GESTION', 'ESCALADA')
                   AND evidencias @> jsonb_build_array(jsonb_build_object('ordenId', ?::text))
                   AND (tipo IN ('DESEMBOLSO_RECHAZADO', 'CUENTA_DESTINO_NO_VERIFICADA', 'ENTREGA_DUPLICADA')
                        OR evidencias @> '[{"hecho": "DEVOLUCION"}]')
                   AND NOT evidencias @> '[{"hecho": "PAGO_DE_OTRO_IMPORTE"}]'""",
                resolucion,
                ahora,
                ordenId.toString());
    }

    /** Lo que el banco informo, en la evidencia de su incidencia. Sin decirlo, es un pago por el importe de la orden. */
    public enum Hecho {
        PAGO,
        DEVOLUCION,
        DEVOLUCION_DE_OTRO_IMPORTE,
        /** La referencia no entra en la columna: no se puede aplicar ni cuenta como devolucion. */
        DEVOLUCION_SIN_REFERENCIA_VALIDA,
        PAGO_DE_OTRO_IMPORTE
    }
}
