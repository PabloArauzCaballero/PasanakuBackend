package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.dominio.HechoContable.Tipo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Los documentos que tienen que estar en el libro, comparados con lo que se le informo ({@code evento_dominio}) y con lo que
 * respondio ({@code enlace_asiento_documento}). Un documento anulado antes de informarse no se informa nunca.
 */
@Repository
public class HechosPorInformarRepositorio {

    /**
     * Todo documento vigente que no se informo. {@code fecha} es la del documento; la cuenta por cobrar no la guarda, asi
     * que sale del evento de su apertura: sin el, queda nula y no se inventa.
     */
    private static final String SIN_INFORMAR =
            """
            (SELECT t.* FROM (
                SELECT 'FACTURA_APROBADA' AS hecho, f.id, 'factura_proveedor|' || f.id AS candado,
                       f.fecha_emision AS fecha, f.moneda, f.monto, f.centro_costo_id,
                       f.cuenta_gasto_id, NULL::varchar AS documento_tipo, NULL::uuid AS documento_id
                  FROM erp.factura_proveedor f
                  LEFT JOIN erp.aprobacion_factura_proveedor a ON a.factura_proveedor_id = f.id
                 WHERE f.asiento_contable_id IS NULL AND f.estado <> 'ANULADA'
                   AND (a.id IS NOT NULL OR f.estado <> 'REGISTRADA') AND NOT erp.fn_ctb_espera_segunda(f.id)
                   AND NOT erp.fn_ctb_anulado('FACTURA', f.id)
                UNION ALL
                SELECT 'PAGO_REGISTRADO', p.id, 'factura_proveedor|' || p.factura_proveedor_id,
                       (p.fecha_pago AT TIME ZONE 'America/La_Paz')::date, p.moneda, p.monto, NULL, NULL, NULL, NULL
                  FROM erp.pago_a_proveedor p
                 WHERE p.asiento_contable_id IS NULL AND NOT erp.fn_ctb_anulado('PAGO', p.id)
                UNION ALL
                SELECT 'CUENTA_ABIERTA', c.id, 'cuenta_por_cobrar|' || c.id, v.fecha, c.moneda, c.monto, NULL, NULL,
                       c.origen_tipo, c.origen_id
                  FROM erp.cuenta_por_cobrar c
                  LEFT JOIN (SELECT agregado_id, (min(ocurrido_en) AT TIME ZONE 'America/La_Paz')::date AS fecha
                               FROM erp.evento_dominio WHERE tipo = 'erp.cuenta_por_cobrar_abierta'
                              GROUP BY agregado_id) v ON v.agregado_id = c.id
                 WHERE NOT erp.fn_ctb_anulado('CUENTA_POR_COBRAR', c.id)
                UNION ALL
                SELECT 'COBRO_REGISTRADO', k.id, 'cuenta_por_cobrar|' || c.id,
                       (k.fecha_cobro AT TIME ZONE 'America/La_Paz')::date, k.moneda, k.monto, NULL, NULL,
                       c.origen_tipo, c.origen_id
                  FROM erp.cobro_cuenta_por_cobrar k
                  JOIN erp.cuenta_por_cobrar c ON c.id = k.cuenta_por_cobrar_id
                 WHERE k.asiento_contable_id IS NULL AND NOT erp.fn_ctb_anulado('COBRO', k.id)
                UNION ALL
                SELECT 'NOTA_DE_CREDITO_EMITIDA', n.id, 'cuenta_por_cobrar|' || c.id,
                       (n.emitida_en AT TIME ZONE 'America/La_Paz')::date, n.moneda, n.monto, NULL, NULL,
                       c.origen_tipo, c.origen_id
                  FROM erp.nota_de_credito n
                  JOIN erp.cuenta_por_cobrar c ON c.id = n.cuenta_por_cobrar_id) t
             WHERE NOT EXISTS (SELECT 1 FROM erp.evento_dominio e
                                WHERE e.tipo = 'erp.hecho_contable' AND e.agregado_id = t.id
                                  AND e.payload->>'hecho' = t.hecho)) d
            """;

    /** Lo informado que el libro no respondio: un documento sin su asiento, o una anulacion sin su contra-asiento. */
    private static final String SIN_ENLACE =
            """
            NOT EXISTS (SELECT 1 FROM erp.enlace_asiento_documento l
                         WHERE l.origen_tipo = e.payload->>'origenTipo' AND l.origen_id = e.agregado_id
                           AND l.hecho = CASE e.tipo WHEN 'erp.hecho_contable_anulado' THEN 'ANULACION' ELSE e.payload->>'hecho' END)
            """;

    private static final Field<String> HECHO = DSL.field("d.hecho", String.class);
    private static final Field<UUID> ID = DSL.field("d.id", UUID.class);
    private static final Field<String> HECHO_INFORMADO = DSL.field(
            "CASE e.tipo WHEN 'erp.hecho_contable_anulado' THEN 'ANULACION' ELSE e.payload->>'hecho' END",
            String.class);

    /** En orden y de a tandas; {@code despuesDe} es la ultima fila de la anterior. */
    public List<Pendiente> sinInformar(DSLContext dsl, Optional<Pendiente> despuesDe, int limite) {
        Condition desde = despuesDe
                .map(p -> DSL.row(HECHO, ID).gt(p.hecho().name(), p.id()))
                .orElse(DSL.noCondition());
        return dsl.selectFrom(DSL.table(SIN_INFORMAR))
                .where(desde)
                .orderBy(HECHO, ID)
                .limit(limite)
                .fetch(HechosPorInformarRepositorio::pendiente);
    }

    /**
     * El mismo documento, vuelto a mirar bajo el candado que toman pagar, cobrar y anular: si mientras tanto se anulo o ya se
     * informo, vacio.
     */
    public Optional<Pendiente> bloqueado(DSLContext dsl, Pendiente pendiente) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", pendiente.candado());
        return dsl.selectFrom(DSL.table(SIN_INFORMAR))
                .where(HECHO.eq(pendiente.hecho().name()).and(ID.eq(pendiente.id())))
                .fetchOptional(HechosPorInformarRepositorio::pendiente);
    }

    /**
     * Vuelve a poner en la cola de salida lo publicado hace {@code dias} o mas que sigue sin asiento, y las anulaciones sin
     * contra-asiento. Es el MISMO evento: quien ya lo consumio lo descarta por su identificador.
     */
    public int reenviar(DSLContext dsl, int dias) {
        return dsl.update(DSL.table("erp.evento_dominio e"))
                .set(DSL.field(DSL.name("estado"), String.class), "PENDIENTE")
                .set(DSL.field(DSL.name("intentos"), Short.class), (short) 0)
                .set(DSL.field(DSL.name("proximo_intento_en"), OffsetDateTime.class), DSL.currentOffsetDateTime())
                .where(DSL.field("e.tipo", String.class).in("erp.hecho_contable", "erp.hecho_contable_anulado"))
                .and(DSL.field("e.estado", String.class).eq("PUBLICADO"))
                .and("e.publicado_en < now() - make_interval(days => ?)", dias)
                .and(SIN_ENLACE)
                .execute();
    }

    /** Cuantos documentos de cada hecho siguen sin asiento, y cuantas anulaciones sin el suyo, un dia despues de informados. */
    public List<Falta> sinAsiento(DSLContext dsl) {
        return dsl.select(HECHO_INFORMADO.as("hecho"), DSL.count().as("cuantos"))
                .from("erp.evento_dominio e")
                .where(DSL.field("e.tipo", String.class).in("erp.hecho_contable", "erp.hecho_contable_anulado"))
                .and("e.ocurrido_en < now() - interval '1 day'")
                .and(SIN_ENLACE)
                .groupBy(HECHO_INFORMADO)
                .orderBy(HECHO_INFORMADO)
                .fetch(HechosPorInformarRepositorio::falta);
    }

    /**
     * Documentos que el ERP da por vigentes y cuyo asiento Contabilidad revirtio desde el libro, por tipo de origen: el
     * listado dice una cosa y el balance otra hasta que se anulen tambien aca.
     */
    public List<Falta> revertidosEnElLibro(DSLContext dsl) {
        return dsl.fetch(
                        """
                SELECT l.origen_tipo AS hecho, count(*)::int AS cuantos
                  FROM erp.enlace_asiento_documento l
                 WHERE l.hecho = 'ANULACION'
                   AND NOT erp.fn_ctb_anulado(CASE l.origen_tipo WHEN 'FACTURA_PROVEEDOR' THEN 'FACTURA'
                                                                 WHEN 'PAGO_PROVEEDOR' THEN 'PAGO'
                                                                 WHEN 'COBRO_ERP' THEN 'COBRO'
                                                                 ELSE l.origen_tipo END, l.origen_id)
                 GROUP BY l.origen_tipo ORDER BY l.origen_tipo
                """)
                .map(HechosPorInformarRepositorio::falta);
    }

    /** Cuantos documentos de cada hecho no se pudieron informar. */
    public List<Falta> cuantosSinInformar(DSLContext dsl) {
        return dsl.select(HECHO.as("hecho"), DSL.count().as("cuantos"))
                .from(DSL.table(SIN_INFORMAR))
                .groupBy(HECHO)
                .orderBy(HECHO)
                .fetch(HechosPorInformarRepositorio::falta);
    }

    private static Falta falta(Record f) {
        return new Falta(f.get("hecho", String.class), f.get("cuantos", Integer.class));
    }

    private static Pendiente pendiente(Record f) {
        String documentoTipo = f.get("documento_tipo", String.class);
        return new Pendiente(
                Tipo.valueOf(f.get("hecho", String.class)),
                f.get("id", UUID.class),
                f.get("candado", String.class),
                Optional.ofNullable(f.get("fecha", LocalDate.class)),
                ListadosDeErpRepositorio.moneda(f),
                f.get("monto", BigDecimal.class),
                Optional.ofNullable(f.get("centro_costo_id", UUID.class)),
                Optional.ofNullable(f.get("cuenta_gasto_id", UUID.class)),
                Optional.ofNullable(documentoTipo)
                        .map(tipo -> new HechoContable.Procedencia(tipo, f.get("documento_id", UUID.class))));
    }

    public record Falta(String hecho, int cuantos) {}

    public record Pendiente(
            Tipo hecho,
            UUID id,
            String candado,
            Optional<LocalDate> fecha,
            String moneda,
            BigDecimal monto,
            Optional<UUID> centroCostoId,
            Optional<UUID> cuentaGastoId,
            Optional<HechoContable.Procedencia> procedencia) {}
}
