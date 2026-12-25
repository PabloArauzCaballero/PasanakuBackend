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
 * R-UIF-23 · lo medido con una cotizacion que despues se corrigio: cual es, la medida vieja al lado de la nueva, y que da ahora
 * cada formulario ya generado. Las dos tablas son append-only.
 */
@Component
public class MedicionCorregidaRepositorio {

    /** Las personas con alguna operacion medida con una cotizacion corregida, de la que espera hace mas a la que hace menos. */
    public List<UUID> titularesPorCorregir(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT o.usuario_id FROM catalogo.tipo_cambio t
                          JOIN cumplimiento.operacion_evaluada_uif o ON o.cotizacion_id = t.id
                         WHERE t.reemplazado_en IS NOT NULL AND o.estado = 'EVALUADA'
                         GROUP BY o.usuario_id ORDER BY min(t.reemplazado_en), o.usuario_id LIMIT ?
                        """,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    /** Sus operaciones medidas con una cotizacion que ya no rige, con la medida vieja, en el orden del libro. */
    public List<Medida> porCorregir(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT o.transaccion_id, o.concepto_operacion, o.monto, o.moneda, o.tipo_cambio_aplicado, o.cotizacion_id,
                               o.cotizacion_fecha, o.cotizacion_fuente, o.monto_equivalente_usd, o.fecha_operacion, o.ocurrida_en
                          FROM cumplimiento.operacion_evaluada_uif o
                          JOIN catalogo.tipo_cambio t ON t.id = o.cotizacion_id
                         WHERE o.usuario_id = ? AND o.estado = 'EVALUADA' AND t.reemplazado_en IS NOT NULL
                         ORDER BY o.ocurrida_en, o.secuencia
                        """,
                        usuarioId)
                .map(OperacionEvaluadaRepositorio::medida);
    }

    /** Cuantas siguen con la medida vieja: se vuelven a medir en la proxima corrida. */
    public int porVolverAMedir(DSLContext dsl) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM catalogo.tipo_cambio t
                          JOIN cumplimiento.operacion_evaluada_uif o ON o.cotizacion_id = t.id
                         WHERE t.reemplazado_en IS NOT NULL AND o.estado = 'EVALUADA'
                        """)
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
