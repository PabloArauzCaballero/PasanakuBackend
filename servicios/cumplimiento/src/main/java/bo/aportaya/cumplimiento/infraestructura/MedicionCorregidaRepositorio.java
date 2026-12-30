package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.CotizacionDelDolar.EnDolares;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Corregida;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.MedidoDeNuevo;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio.Medida;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * R-UIF-23 · lo medido con una cotizacion que ya no es la de su dia (se corrigio, o llego otra despues): cual es, la medida vieja al lado de la nueva, y que da ahora
 * cada formulario ya generado. Las dos tablas son append-only.
 */
@Component
public class MedicionCorregidaRepositorio {

    /**
     * Las operaciones cuya medida ya no es la que corresponde a su dia: la cotizacion se corrigio, o la del dia (o la oficial) llego
     * despues de medirlas. Asi la medida no depende de la hora en que se cargo. Mira todos los dias que toca una cotizacion, sin
     * importar cuando se cargo: una correccion que no se pudo aplicar a tiempo no se pierde. Si la que rige vale lo mismo, no hay nada que volver a medir. Lo medido antes de
     * guardar con que fila del catalogo se midio queda como esta.
     */
    private static final String POR_CORREGIR =
            """
            WITH rige AS (
              SELECT d.dia, r.tipo_cambio
                FROM (SELECT DISTINCT t.fecha + g AS dia
                        FROM catalogo.tipo_cambio t CROSS JOIN generate_series(0, ?) g
                       WHERE t.moneda_origen = 'USD' AND t.moneda_destino = 'BOB' AND t.fuente IN ('BCB', 'MANUAL')
                         AND t.reemplazado_en IS NULL AND t.cargado_en >= COALESCE(?::timestamptz, '-infinity')) d
                CROSS JOIN LATERAL (
                  SELECT c.tipo_cambio FROM catalogo.tipo_cambio c
                   WHERE c.moneda_origen = 'USD' AND c.moneda_destino = 'BOB' AND c.fuente IN ('BCB', 'MANUAL')
                     AND c.reemplazado_en IS NULL AND c.fecha BETWEEN cumplimiento.fn_uif_cotizacion_desde(d.dia, ?) AND d.dia
                   ORDER BY c.fecha DESC, (c.fuente = 'BCB') DESC LIMIT 1) r),
            por_corregir AS (
              SELECT o.* FROM cumplimiento.operacion_evaluada_uif o JOIN rige ON rige.dia = o.fecha_operacion
               WHERE o.estado = 'EVALUADA' AND o.moneda = 'BOB' AND o.cotizacion_id IS NOT NULL
                 AND o.tipo_cambio_aplicado <> rige.tipo_cambio)
            """;

    /**
     * Las personas con alguna, de la operacion mas vieja a la mas nueva.
     *
     * @param desde solo los dias que toca una cotizacion cargada desde entonces; nulo = todos
     */
    public List<UUID> titularesPorCorregir(DSLContext dsl, int vigenciaEnDias, OffsetDateTime desde, int limite) {
        return dsl.fetch(
                        POR_CORREGIR
                                + "SELECT usuario_id FROM por_corregir GROUP BY usuario_id ORDER BY min(ocurrida_en), usuario_id LIMIT ?",
                        vigenciaEnDias,
                        desde,
                        vigenciaEnDias,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    /** Las de una persona, con la medida vieja, en el orden del libro. */
    public List<Medida> porCorregir(DSLContext dsl, UUID usuarioId, int vigenciaEnDias) {
        return dsl.fetch(
                        POR_CORREGIR
                                + "SELECT * FROM por_corregir WHERE usuario_id = ? ORDER BY ocurrida_en, secuencia",
                        vigenciaEnDias,
                        (OffsetDateTime) null,
                        vigenciaEnDias,
                        usuarioId)
                .map(OperacionEvaluadaRepositorio::medida);
    }

    /** Cuantas siguen con la medida vieja: se vuelven a medir en la proxima corrida. */
    public int porVolverAMedir(DSLContext dsl, int vigenciaEnDias) {
        return dsl.fetchOne(
                        POR_CORREGIR + "SELECT count(*)::int FROM por_corregir",
                        vigenciaEnDias,
                        (OffsetDateTime) null,
                        vigenciaEnDias)
                .get(0, Integer.class);
    }

    public List<Corregida> corregidas(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT c.*, o.fecha_operacion, count(*) OVER ()::int AS total
                          FROM cumplimiento.medicion_corregida_uif c
                          JOIN cumplimiento.operacion_evaluada_uif o ON o.transaccion_id = c.transaccion_id
                         ORDER BY c.corregida_en DESC, c.id LIMIT ?
                        """,
                        limite)
                .map(f -> new Corregida(
                        f.get("transaccion_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("fecha_operacion", LocalDate.class),
                        f.get("usd_anterior", BigDecimal.class),
                        f.get("usd_nuevo", BigDecimal.class),
                        f.get("cambio_anterior", BigDecimal.class),
                        f.get("cambio_nuevo", BigDecimal.class),
                        f.get("medida_anterior_en", OffsetDateTime.class),
                        f.get("corregida_en", OffsetDateTime.class),
                        f.get("total", Integer.class)));
    }

    /** De cada formulario, su ultima medicion; primero los que ya no alcanzan, que son los que hay que mirar. */
    public List<MedidoDeNuevo> medidosDeNuevo(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT v.*, r.usuario_id, r.formulario, r.periodo_remision, r.umbral_aplicado_usd,
                               CASE WHEN r.es_acumulada THEN r.monto_acumulado_ventana ELSE r.monto_equivalente_usd END AS antes,
                               count(*) OVER ()::int AS total
                          FROM (SELECT DISTINCT ON (registro_operacion_id) registro_operacion_id, usd_medido, alcanza, medido_en
                                  FROM cumplimiento.formulario_medido_de_nuevo_uif
                                 ORDER BY registro_operacion_id, medido_en DESC) v
                          JOIN cumplimiento.registro_operacion_relevante r ON r.id = v.registro_operacion_id
                         ORDER BY v.alcanza, v.medido_en DESC, r.id LIMIT ?
                        """,
                        limite)
                .map(f -> new MedidoDeNuevo(
                        f.get("registro_operacion_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("formulario", String.class),
                        f.get("periodo_remision", String.class).trim(),
                        f.get("antes", BigDecimal.class),
                        f.get("usd_medido", BigDecimal.class),
                        f.get("umbral_aplicado_usd", BigDecimal.class),
                        f.get("alcanza", Boolean.class),
                        f.get("medido_en", OffsetDateTime.class),
                        f.get("total", Integer.class)));
    }

    /** Guarda las dos medidas y deja vigente la nueva, en la misma sentencia: no queda una sin la otra. */
    public void corregir(DSLContext dsl, UUID usuarioId, Medida vieja, EnDolares nueva) {
        int tocadas = dsl.execute(
                """
                WITH anterior AS (
                  INSERT INTO cumplimiento.medicion_corregida_uif
                      (id, transaccion_id, cotizacion_anterior_id, usuario_id, cambio_anterior, usd_anterior, medida_anterior_en,
                       cotizacion_nueva_id, cambio_nuevo, usd_nuevo, corregida_en)
                  SELECT gen_random_uuid(), o.transaccion_id, o.cotizacion_id, o.usuario_id, o.tipo_cambio_aplicado,
                         o.monto_equivalente_usd, o.evaluada_en, ?, ?::numeric, ?::numeric, clock_timestamp()
                    FROM cumplimiento.operacion_evaluada_uif o
                   WHERE o.transaccion_id = ? AND o.usuario_id = ? AND o.cotizacion_id = ?
                  RETURNING transaccion_id, cotizacion_anterior_id)
                UPDATE cumplimiento.operacion_evaluada_uif o
                   SET tipo_cambio_aplicado = ?::numeric, cotizacion_id = ?, cotizacion_fecha = ?::date, cotizacion_fuente = ?,
                       monto_equivalente_usd = ?::numeric, evaluada_en = clock_timestamp()
                  FROM anterior a
                 WHERE o.transaccion_id = a.transaccion_id AND o.cotizacion_id = a.cotizacion_anterior_id
                """,
                nueva.cotizacionId(),
                nueva.tasa(),
                nueva.monto(),
                vieja.transaccionId(),
                usuarioId,
                vieja.enDolares().cotizacionId(),
                nueva.tasa(),
                nueva.cotizacionId(),
                nueva.cotizacion().fecha(),
                nueva.cotizacion().fuente(),
                nueva.monto());
        if (tocadas != 1) {
            throw new IllegalStateException("La medicion cambio mientras se la corregia: se reintenta");
        }
    }

    /** Lo que da ahora un formulario acumulado que ya existe. El formulario no se toca. */
    public void medirDeNuevo(DSLContext dsl, UUID registroId, LocalDate ventanaDesde, BigDecimal usd, boolean alcanza) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.formulario_medido_de_nuevo_uif
                    (id, registro_operacion_id, ventana_desde, usd_medido, alcanza, medido_en)
                VALUES (gen_random_uuid(), ?, ?::date, ?::numeric, ?, clock_timestamp())
                """,
                registroId,
                ventanaDesde,
                usd,
                alcanza);
    }

    /** Lo mismo para los formularios de una sola operacion: los que ya tenian estas, contra su propio umbral. */
    public void medirDeNuevoLosIndividuales(DSLContext dsl, List<UUID> transacciones) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.formulario_medido_de_nuevo_uif
                    (id, registro_operacion_id, ventana_desde, usd_medido, alcanza, medido_en)
                SELECT gen_random_uuid(), r.id, NULL, o.monto_equivalente_usd, o.monto_equivalente_usd >= r.umbral_aplicado_usd,
                       clock_timestamp()
                  FROM cumplimiento.registro_operacion_relevante r
                  JOIN cumplimiento.operacion_evaluada_uif o ON o.transaccion_id = r.transaccion_id
                 WHERE r.transaccion_id = ANY(?::uuid[]) AND NOT r.es_acumulada AND r.cotizacion_id IS DISTINCT FROM o.cotizacion_id
                """,
                (Object) transacciones.toArray(UUID[]::new));
    }
}
