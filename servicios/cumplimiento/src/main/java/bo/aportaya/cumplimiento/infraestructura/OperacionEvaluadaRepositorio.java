package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar;
import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code operacion_evaluada_uif}: una fila por transaccion confirmada, y lo que el motor de umbrales lee de ella. */
@Component
public class OperacionEvaluadaRepositorio {

    public static final String EVALUADA = "EVALUADA";
    public static final String SIN_TITULAR = "SIN_TITULAR";
    public static final String PENDIENTE_TIPO_CAMBIO = "PENDIENTE_TIPO_CAMBIO";
    public static final String PENDIENTE_UMBRAL = "PENDIENTE_UMBRAL";

    /**
     * Un evaluador a la vez por persona, hasta el fin de la transaccion. Sin esto, dos operaciones simultaneas leerian la
     * ventana sin verse y ninguna alcanzaria el umbral que alcanzan juntas.
     */
    public void bloquearPersona(DSLContext dsl, UUID usuarioId) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtextextended(?, 41))", "uif:" + usuarioId);
    }

    /** El estado de la fila de esa transaccion, si ya se recibio. */
    public Optional<String> estadoDe(DSLContext dsl, UUID transaccionId) {
        return dsl.fetchOptional(
                        "SELECT estado FROM cumplimiento.operacion_evaluada_uif WHERE transaccion_id = ?",
                        transaccionId)
                .map(f -> f.get(0, String.class));
    }

    /** Alta, o cambio de una pendiente a su estado nuevo. Una fila ya medida no se vuelve a tocar. */
    public void guardar(DSLContext dsl, Operacion o, String concepto, LocalDate fecha, Resultado r) {
        EnDolares m = r.medido();
        CotizacionDelDolar c = m == null ? null : m.cotizacion();
        dsl.execute(
                """
                INSERT INTO cumplimiento.operacion_evaluada_uif
                    (id, transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                     tipo_cambio_aplicado, cotizacion_id, cotizacion_fecha, cotizacion_fuente, monto_equivalente_usd,
                     fecha_operacion, ocurrida_en, estado, evaluada_en, registrada_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?::numeric, ?, ?::numeric, ?, ?::date, ?, ?::numeric,
                        ?::date, ?::timestamptz, ?, ?::timestamptz, now())
                ON CONFLICT (transaccion_id) DO UPDATE
                   SET estado = EXCLUDED.estado, tipo_cambio_aplicado = EXCLUDED.tipo_cambio_aplicado,
                       cotizacion_id = EXCLUDED.cotizacion_id, cotizacion_fecha = EXCLUDED.cotizacion_fecha,
                       cotizacion_fuente = EXCLUDED.cotizacion_fuente,
                       monto_equivalente_usd = EXCLUDED.monto_equivalente_usd, evaluada_en = EXCLUDED.evaluada_en
                 WHERE cumplimiento.operacion_evaluada_uif.estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL')
                """,
                o.transaccionId(),
                o.secuencia(),
                o.titularId().orElse(null),
                o.tipo(),
                concepto,
                o.monto(),
                o.moneda(),
                m == null ? null : m.tasa(),
                c == null ? null : c.id(),
                c == null ? null : c.fecha(),
                c == null ? null : c.fuente(),
                m == null ? null : m.monto(),
                fecha,
                o.ocurridaEn(),
                r.estado(),
                r.evaluadaEn());
    }

    /** La ventana mas larga que rige hoy: hasta donde hay que mirar hacia atras para medir una operacion. */
    public int ventanaMasLarga(DSLContext dsl) {
        return dsl.fetchOne(
                        """
                        SELECT COALESCE(max(ventana_dias_calendario), 1)::int
                          FROM catalogo.umbral_reporte_uif WHERE activo
                        """)
                .get(0, Integer.class);
    }

    /** Los conceptos que suman juntos: los del mismo inciso (art. 52 I i: carga y/o retiro, «en su conjunto»). */
    public List<String> conceptosDelInciso(DSLContext dsl, String formulario, String inciso) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT concepto_operacion FROM catalogo.umbral_reporte_uif
                         WHERE formulario = ? AND inciso = ? AND es_acumulado AND activo
                        """,
                        formulario,
                        inciso)
                .map(f -> f.get(0, String.class));
    }

    /** Las operaciones medidas de la persona en esos conceptos y dias, en el orden del libro. */
    public List<Medida> enVentana(
            DSLContext dsl, UUID usuarioId, Collection<String> conceptos, LocalDate desde, LocalDate hasta) {
        return dsl.fetch(
                        """
                        SELECT transaccion_id, secuencia, tipo_transaccion, concepto_operacion, monto, moneda,
                               tipo_cambio_aplicado, cotizacion_id, cotizacion_fecha, cotizacion_fuente, monto_equivalente_usd,
                               fecha_operacion, ocurrida_en
                          FROM cumplimiento.operacion_evaluada_uif
                         WHERE usuario_id = ? AND estado = 'EVALUADA' AND concepto_operacion = ANY(?::varchar[])
                           AND fecha_operacion BETWEEN ?::date AND ?::date
                         ORDER BY ocurrida_en, secuencia
                        """,
                        usuarioId,
                        conceptos.toArray(String[]::new),
                        desde,
                        hasta)
                .map(OperacionEvaluadaRepositorio::medida);
    }

    /** Los registros acumulados de la persona para ese inciso, en cualquiera de sus vigencias, con su ultima medicion. */
    public List<RegistroPrevio> registradas(DSLContext dsl, UUID usuarioId, String formulario, String inciso) {
        return dsl.fetch(
                        """
                        SELECT r.id, r.transaccion_id, r.fecha_operacion, COALESCE(v.ventana_desde, r.ventana_desde) AS desde,
                               COALESCE(v.usd_medido, r.monto_acumulado_ventana) AS medido, COALESCE(v.alcanza, true) AS alcanza
                          FROM cumplimiento.registro_operacion_relevante r
                          JOIN catalogo.umbral_reporte_uif u ON u.id = r.umbral_reporte_id
                          LEFT JOIN LATERAL (
                            SELECT m.ventana_desde, m.usd_medido, m.alcanza
                              FROM cumplimiento.formulario_medido_de_nuevo_uif m
                             WHERE m.registro_operacion_id = r.id ORDER BY m.medido_en DESC LIMIT 1) v ON true
                         WHERE r.usuario_id = ? AND u.formulario = ? AND u.inciso = ? AND u.es_acumulado
                        """,
                        usuarioId,
                        formulario,
                        inciso)
                .map(f -> new RegistroPrevio(
                        f.get("id", UUID.class),
                        f.get("transaccion_id", UUID.class),
                        f.get("fecha_operacion", OffsetDateTime.class),
                        f.get("desde", LocalDate.class),
                        f.get("medido", BigDecimal.class),
                        f.get("alcanza", Boolean.class)));
    }

    /** Hasta donde la puesta al dia ya confirmo, con un margen para las que confirmaron fuera de orden. */
    public long cursor(DSLContext dsl, OffsetDateTime anterioresA) {
        return dsl.fetchOne(
                        """
                        SELECT COALESCE(max(secuencia), 0) FROM cumplimiento.operacion_evaluada_uif
                         WHERE cotejada_en IS NOT NULL AND ocurrida_en < ?::timestamptz
                        """,
                        anterioresA)
                .get(0, Long.class);
    }

    public int cotejar(DSLContext dsl, UUID transaccionId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE cumplimiento.operacion_evaluada_uif SET cotejada_en = ?::timestamptz
                 WHERE transaccion_id = ? AND cotejada_en IS NULL
                """,
                ahora,
                transaccionId);
    }

    /** Las que siguen sin medir, de la mas antigua a la mas nueva. */
    public List<Operacion> pendientes(DSLContext dsl, long despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT transaccion_id, secuencia, tipo_transaccion, usuario_id, monto, moneda, ocurrida_en
                          FROM cumplimiento.operacion_evaluada_uif
                         WHERE estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL') AND secuencia > ?
                         ORDER BY secuencia LIMIT ?
                        """,
                        despuesDe,
                        limite)
                .map(f -> new Operacion(
                        f.get("transaccion_id", UUID.class),
                        f.get("secuencia", Long.class),
                        f.get("tipo_transaccion", String.class),
                        Optional.ofNullable(f.get("usuario_id", UUID.class)),
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class).trim(),
                        f.get("ocurrida_en", OffsetDateTime.class)));
    }

    /** Lo que se midio en su momento, tal cual: volver a calcularlo cambiaria un importe ya informado. */
    private static EnDolares yaMedido(Record f) {
        BigDecimal usd = f.get("monto_equivalente_usd", BigDecimal.class);
        return "USD".equals(f.get("moneda", String.class).trim())
                ? EnDolares.sinConvertir(usd)
                : new EnDolares(
                        usd,
                        new CotizacionDelDolar(
                                f.get("cotizacion_id", UUID.class),
                                f.get("tipo_cambio_aplicado", BigDecimal.class),
                                f.get("cotizacion_fecha", LocalDate.class),
                                f.get("cotizacion_fuente", String.class)));
    }

    static Medida medida(Record f) {
        return new Medida(
                f.get("transaccion_id", UUID.class),
                f.get("concepto_operacion", String.class),
                f.get("monto", BigDecimal.class),
                f.get("moneda", String.class).trim(),
                yaMedido(f),
                f.get("fecha_operacion", LocalDate.class),
                f.get("ocurrida_en", OffsetDateTime.class));
    }

    /**
     * Un registro acumulado que ya existe.
     *
     * @param alcanza falso si, al volver a medir con la cotizacion corregida, su ventana ya no llega al umbral (R-UIF-23)
     */
    public record RegistroPrevio(
            UUID id,
            UUID transaccionId,
            OffsetDateTime ocurridaEn,
            LocalDate ventanaDesde,
            BigDecimal medido,
            boolean alcanza) {}

    /** Con que se midio; los importes van vacios mientras falte la cotizacion o el umbral. */
    public record Resultado(String estado, EnDolares medido, OffsetDateTime evaluadaEn) {}

    public record Medida(
            UUID transaccionId,
            String concepto,
            BigDecimal monto,
            String moneda,
            EnDolares enDolares,
            LocalDate fecha,
            OffsetDateTime ocurridaEn) {

        public Medida con(EnDolares otra) {
            return new Medida(transaccionId, concepto, monto, moneda, otra, fecha, ocurridaEn);
        }

        public BigDecimal montoUsd() {
            return enDolares.monto();
        }
    }
}
