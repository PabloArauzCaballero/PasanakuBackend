package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.DiaSinCotizacion;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Formulario;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.FueraDeReporte;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.SinFormulario;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.SinMedir;
import bo.aportaya.cumplimiento.dominio.Seudonimo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-41 y CU-42 · lo que Cumplimiento lee: los formularios generados y lo que el control encuentra incompleto. */
@Component
public class FormulariosDeOperacionesRepositorio {

    /** Del mas nuevo al mas viejo. El titular sale entero solo para el rastro: al contrato va enmascarado. */
    public List<Formulario> formularios(DSLContext dsl, Filtro f) {
        return dsl.fetch(
                        """
                        SELECT r.id, r.usuario_id, r.transaccion_id, r.formulario, r.concepto_operacion, r.es_acumulada,
                               r.monto, r.moneda, r.monto_equivalente_usd, r.monto_acumulado_ventana,
                               r.umbral_aplicado_usd, r.periodo_remision, r.fecha_operacion, r.registrada_en, r.exento,
                               u.inciso, u.base_normativa,
                               r.origen_declarado IS NOT NULL OR EXISTS (
                                 SELECT 1 FROM cumplimiento.declaracion_origen_fondos d
                                  WHERE d.transaccion_id = r.transaccion_id AND d.usuario_id = r.usuario_id) AS declarada,
                               u.exige_declaracion_origen_destino AS exige
                          FROM cumplimiento.registro_operacion_relevante r
                          JOIN catalogo.umbral_reporte_uif u ON u.id = r.umbral_reporte_id
                         WHERE (?::varchar IS NULL OR r.periodo_remision = ?)
                           AND r.formulario = ANY(?::varchar[])
                           AND (?::timestamptz IS NULL OR (r.registrada_en, r.id) < (?::timestamptz, ?::uuid))
                           AND (NOT ? OR (u.exige_declaracion_origen_destino AND NOT r.exento
                                AND r.origen_declarado IS NULL AND NOT EXISTS (
                                  SELECT 1 FROM cumplimiento.declaracion_origen_fondos d
                                   WHERE d.transaccion_id = r.transaccion_id AND d.usuario_id = r.usuario_id)))
                         ORDER BY r.registrada_en DESC, r.id DESC LIMIT ?
                        """,
                        f.periodo(),
                        f.periodo(),
                        f.formularios().toArray(String[]::new),
                        f.antesDe(),
                        f.antesDe(),
                        f.antesDeId(),
                        f.soloSinDeclaracion(),
                        f.limite())
                .map(r -> new Formulario(
                        r.get("id", UUID.class),
                        r.get("usuario_id", UUID.class),
                        Seudonimo.enmascarar(r.get("usuario_id", UUID.class).toString()),
                        r.get("transaccion_id", UUID.class),
                        r.get("formulario", String.class),
                        r.get("inciso", String.class),
                        r.get("concepto_operacion", String.class),
                        r.get("base_normativa", String.class),
                        r.get("es_acumulada", Boolean.class),
                        r.get("monto", BigDecimal.class),
                        r.get("moneda", String.class).trim(),
                        r.get("monto_equivalente_usd", BigDecimal.class),
                        r.get("monto_acumulado_ventana", BigDecimal.class),
                        r.get("umbral_aplicado_usd", BigDecimal.class),
                        r.get("periodo_remision", String.class).trim(),
                        r.get("fecha_operacion", OffsetDateTime.class),
                        r.get("registrada_en", OffsetDateTime.class),
                        declaracion(
                                r.get("exige", Boolean.class),
                                r.get("exento", Boolean.class),
                                r.get("declarada", Boolean.class))));
    }

    private static String declaracion(boolean exige, boolean exento, boolean declarada) {
        if (declarada) {
            return "DECLARADA";
        }
        return exige && !exento ? "PENDIENTE" : "NO_CORRESPONDE";
    }

    /** Las que debian dejar formulario y no lo tienen (R-UIF-21): cuantas, y las primeras. */
    public List<SinFormulario> sinFormulario(DSLContext dsl, LocalDate desde, LocalDate hasta, int limite) {
        return dsl.fetch(
                        """
                        SELECT transaccion_id, formulario, fecha_operacion, count(*) OVER () AS total
                          FROM cumplimiento.fn_uif_formularios_faltantes(?::date, ?::date)
                         ORDER BY fecha_operacion, transaccion_id, formulario LIMIT ?
                        """,
                        desde,
                        hasta,
                        limite)
                .map(r -> new SinFormulario(
                        r.get("transaccion_id", UUID.class),
                        r.get("formulario", String.class),
                        r.get("fecha_operacion", LocalDate.class),
                        r.get("total", Integer.class)));
    }

    /** R-UIF-24 · los de un mes ya reportado que no estan en ningun reporte, del mas viejo al mas nuevo. */
    public List<FueraDeReporte> fueraDeReporte(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT registro_id, formulario, periodo, registrada_en, reporte_generado_en, count(*) OVER () AS total
                          FROM cumplimiento.fn_uif_registros_fuera_de_reporte()
                         ORDER BY registrada_en, registro_id LIMIT ?
                        """,
                        limite)
                .map(r -> new FueraDeReporte(
                        r.get("registro_id", UUID.class),
                        r.get("formulario", String.class),
                        r.get("periodo", String.class),
                        r.get("registrada_en", OffsetDateTime.class),
                        r.get("reporte_generado_en", OffsetDateTime.class),
                        r.get("total", Integer.class)));
    }

    /** Desde que dia rige el primer umbral activo: lo anterior no tenia con que medirse. */
    public Optional<LocalDate> vigenciaDesde(DSLContext dsl) {
        return Optional.ofNullable(
                dsl.fetchOne("SELECT min(vigente_desde) AS desde FROM catalogo.umbral_reporte_uif WHERE activo")
                        .get("desde", LocalDate.class));
    }

    /** Las sin medir anteriores a la vigencia: son un dato, no una falla del control. */
    public int anterioresALaVigencia(DSLContext dsl, LocalDate vigencia) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM cumplimiento.operacion_evaluada_uif
                         WHERE estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL') AND fecha_operacion < ?::date
                        """,
                        vigencia)
                .get(0, Integer.class);
    }

    /** Las recibidas desde {@code vigencia} que no se pudieron medir (R-UIF-20), de la mas vieja a la mas nueva. */
    public List<SinMedir> sinMedir(DSLContext dsl, LocalDate vigencia, int limite) {
        return dsl.fetch(
                        """
                        SELECT transaccion_id, estado, moneda, fecha_operacion, registrada_en, count(*) OVER () AS total
                          FROM cumplimiento.operacion_evaluada_uif
                         WHERE estado IN ('PENDIENTE_TIPO_CAMBIO', 'PENDIENTE_UMBRAL') AND fecha_operacion >= ?::date
                         ORDER BY registrada_en, transaccion_id LIMIT ?
                        """,
                        vigencia,
                        limite)
                .map(r -> new SinMedir(
                        r.get("transaccion_id", UUID.class),
                        r.get("estado", String.class),
                        r.get("moneda", String.class).trim(),
                        r.get("fecha_operacion", LocalDate.class),
                        r.get("registrada_en", OffsetDateTime.class),
                        r.get("total", Integer.class)));
    }

    /** Por dia, cuantas esperan una cotizacion (condicion 102), de la mas vieja a la mas nueva. Sin personas ni importes. */
    public List<DiaSinCotizacion> sinCotizacion(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT fecha_operacion, count(*)::int AS cuantas FROM cumplimiento.operacion_evaluada_uif
                         WHERE estado = 'PENDIENTE_TIPO_CAMBIO' GROUP BY fecha_operacion ORDER BY fecha_operacion
                        """)
                .map(r -> new DiaSinCotizacion(
                        r.get("fecha_operacion", LocalDate.class), r.get("cuantas", Integer.class)));
    }

    public record Filtro(
            String periodo,
            List<String> formularios,
            boolean soloSinDeclaracion,
            OffsetDateTime antesDe,
            UUID antesDeId,
            int limite) {}
}
