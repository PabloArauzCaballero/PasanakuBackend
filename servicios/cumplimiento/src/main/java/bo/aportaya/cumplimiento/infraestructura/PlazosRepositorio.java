package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Situacion;
import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Los plazos de Cumplimiento (R-UIF-24). Que vence y cuando lo dice la base: la pantalla y la alarma leen la misma funcion. */
@Repository
public class PlazosRepositorio {

    /** Deja los numeros de ese tipo como dice la configuracion. {@code rige_desde} queda en el dia en que se cargo por primera vez. */
    public void configurar(
            DSLContext dsl, Tipo tipo, int diasDeAviso, Optional<Integer> horas, LocalDate hoy, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.plazo_de_cumplimiento AS z
                    (tipo, dias_de_aviso, horas_para_tomarla, rige_desde, actualizado_en)
                VALUES (?, ?::smallint, ?::integer, ?::date, ?::timestamptz)
                ON CONFLICT (tipo) DO UPDATE
                   SET dias_de_aviso = EXCLUDED.dias_de_aviso, horas_para_tomarla = EXCLUDED.horas_para_tomarla,
                       actualizado_en = EXCLUDED.actualizado_en
                 WHERE (z.dias_de_aviso, z.horas_para_tomarla)
                       IS DISTINCT FROM (EXCLUDED.dias_de_aviso, EXCLUDED.horas_para_tomarla)
                """,
                tipo.name(),
                diasDeAviso,
                horas.orElse(null),
                hoy,
                ahora);
    }

    /** Lo que vencio primero; lo que no tiene plazo definido, al final. */
    public List<PlazoDeCumplimiento> pagina(DSLContext dsl, OffsetDateTime ahora, Optional<Cursor> desde, int limite) {
        return dsl.fetch(
                        """
                        SELECT tipo, referencia_id, referencia, vence_en, situacion,
                               ((vence_en - interval '1 microsecond') AT TIME ZONE 'America/La_Paz')::date AS vence_el
                          FROM cumplimiento.fn_plazos_de_cumplimiento(?::timestamptz)
                         WHERE ?::uuid IS NULL
                            OR (COALESCE(vence_en, 'infinity'::timestamptz), referencia_id)
                               > (COALESCE(?::timestamptz, 'infinity'::timestamptz), ?::uuid)
                         ORDER BY COALESCE(vence_en, 'infinity'::timestamptz), referencia_id
                         LIMIT ?
                        """,
                        ahora,
                        desde.map(Cursor::id).orElse(null),
                        desde.flatMap(Cursor::venceEn).orElse(null),
                        desde.map(Cursor::id).orElse(null),
                        limite)
                .map(f -> new PlazoDeCumplimiento(
                        Tipo.valueOf(f.get("tipo", String.class)),
                        f.get("referencia_id", UUID.class),
                        Optional.ofNullable(f.get("referencia", String.class)),
                        Optional.ofNullable(f.get("vence_en", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("vence_el", LocalDate.class)),
                        Situacion.valueOf(f.get("situacion", String.class))));
    }

    public Map<Situacion, Integer> totales(DSLContext dsl, OffsetDateTime ahora) {
        var totales = new EnumMap<Situacion, Integer>(Situacion.class);
        for (Situacion s : Situacion.values()) {
            totales.put(s, 0);
        }
        dsl.fetch(
                        """
                        SELECT situacion, count(*)::int AS cuantos
                          FROM cumplimiento.fn_plazos_de_cumplimiento(?::timestamptz) GROUP BY situacion
                        """,
                        ahora)
                .forEach(f -> totales.put(
                        Situacion.valueOf(f.get("situacion", String.class)), f.get("cuantos", Integer.class)));
        return totales;
    }

    public record Cursor(Optional<OffsetDateTime> venceEn, UUID id) {}
}
