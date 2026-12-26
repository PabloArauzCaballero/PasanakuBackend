package bo.aportaya.cumplimiento;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** Un pendiente de cada tipo, con la fecha que pide la prueba. Todo sintetico, escrito como el dueno de la base. */
final class CasosConPlazo {

    private static final List<String> TABLAS = List.of(
            "calificacion_riesgo_cliente",
            "revision_periodica_kyc",
            "reclamo_cliente",
            "requerimiento_autoridad",
            "reporte_regulatorio",
            "plan_continuidad",
            "alerta_monitoreo_lft");

    private final DSLContext dsl;
    private final FixturaDeCumplimiento fixtura;

    CasosConPlazo(DSLContext dsl, FixturaDeCumplimiento fixtura) {
        this.dsl = dsl;
        this.fixtura = fixtura;
    }

    /** Lo que vence ese dia en Bolivia, uno de cada tipo. La alerta supone 24 horas para tomarla. */
    void unoDeCada(String dia) {
        revision(dia, 6);
        reclamo(dia);
        oficio(dia);
        generado(
                reporteEventual(),
                dia.substring(0, 7),
                LocalDate.parse(dia).minusDays(10).toString(),
                dia);
        planDeContinuidad(dia);
        alerta(LocalDate.parse(dia).minusDays(1) + "T23:59:59-04:00");
    }

    UUID revision(String dia, int meses) {
        UUID persona = fixtura.usuario();
        dsl.execute(
                """
                INSERT INTO cumplimiento.calificacion_riesgo_cliente
                    (usuario_id, nivel, puntaje_total, nivel_dd_requerido, periodicidad_revision_meses, vigente_desde,
                     proxima_revision)
                VALUES (?, 'ALTO', 10, 'REFORZADA', ?, '2015-01-01', ?::date)
                """,
                persona,
                (short) meses,
                dia);
        return persona;
    }

    void revisada(UUID persona, String dia) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.revision_periodica_kyc
                    (usuario_id, ejecutada_por, fecha_programada, fecha_ejecutada, resultado, estado, fundamento, respaldo, registrada_en)
                VALUES (?, ?, ?::date, ?::date, 'RATIFICADA', 'EJECUTADA', 'Revision sintetica: datos y movimientos sin cambios',
                        'EXP-1', (?::date + time '12:00') AT TIME ZONE 'America/La_Paz')
                """,
                persona,
                fixtura.usuario(),
                dia,
                dia,
                dia);
    }

    UUID calificacionDe(UUID persona) {
        return dsl.fetchSingle(
                        "SELECT id FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        persona)
                .get(0, UUID.class);
    }

    private void reclamo(String dia) {
        String codigo = UUID.randomUUID().toString().substring(0, 18);
        UUID punto = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.punto_reclamo (id, codigo, tipo, descripcion, horario, activo)
                VALUES (?, ?, 'APP', 'Punto de prueba', 'Siempre', true)
                """,
                punto,
                codigo);
        dsl.execute(
                """
                INSERT INTO cumplimiento.reclamo_cliente
                    (codigo, usuario_id, punto_reclamo_id, categoria, producto, descripcion, canal_ingreso, estado,
                     fecha_ingreso, dias_habiles_plazo, plazo_respuesta, conservar_hasta)
                VALUES (?, ?, ?, 'SALDO', 'BILLETERA', 'Reclamo de prueba', 'APP', 'INGRESADO', ?::date - 3, 5, ?::timestamptz,
                        ?::date + 7300)
                """,
                codigo,
                fixtura.usuario(),
                punto,
                dia,
                dia + "T23:59:59-04:00",
                dia);
    }

    private void oficio(String dia) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.requerimiento_autoridad
                    (autoridad, numero_oficio, plazo_respuesta, alcance, documento_url, hash_documento, estado, registrado_por)
                VALUES ('ASFI', ?, ?::timestamptz, 'Alcance sintetico', 'https://ejemplo.invalid/', repeat('b', 64), 'RECIBIDO', ?)
                """,
                "OF-" + UUID.randomUUID(),
                dia + "T23:59:59-04:00",
                fixtura.usuario());
    }

    private UUID reporteEventual() {
        return reporteObligatorio("EVENTUAL", 0);
    }

    UUID reporteObligatorio(String periodicidad, int plazoDias) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.catalogo_reporte_regulatorio
                    (id, codigo, organismo, nombre, periodicidad, formato, plazo_dias, base_normativa, obligatorio, activo)
                VALUES (?, ?, 'UIF', 'Reporte de prueba', ?, 'TXT', ?, 'Sintetica', true, true)
                """,
                id,
                "PZ-" + id.toString().substring(0, 8),
                periodicidad,
                (short) plazoDias);
        return id;
    }

    UUID generado(UUID catalogo, String periodo, String corte, String limite) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.reporte_regulatorio
                    (id, catalogo_reporte_id, periodo, fecha_corte, estado, reporte_en_cero, fecha_limite)
                VALUES (?, ?, ?, ?::date, 'GENERADO', true, ?::date)
                """,
                id,
                catalogo,
                periodo,
                corte,
                limite);
        return id;
    }

    void enviado(UUID reporte) {
        dsl.execute(
                """
                UPDATE cumplimiento.reporte_regulatorio SET estado = 'ENVIADO', aprobado_por = ?, generado_por = ? WHERE id = ?
                """,
                fixtura.usuario(),
                fixtura.usuario(),
                reporte);
    }

    private void planDeContinuidad(String dia) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.plan_continuidad
                    (proceso_critico, rto_minutos, rpo_minutos, estrategia, periodicidad_prueba_meses, vigente_desde, proxima_prueba)
                VALUES (?, 60, 15, 'Sintetica', 6, '2015-01-01', ?::date)
                """,
                "Proceso " + UUID.randomUUID(),
                dia);
    }

    void alerta(String detectadaEn) {
        UUID regla = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.regla_monitoreo_lft
                    (id, codigo, tipologia, descripcion, expresion, ventana_evaluacion, severidad, accion_automatica,
                     fuente_normativa, activa, vigente_desde)
                VALUES (?, ?, 'FRACCIONAMIENTO', 'Regla de prueba', '{}'::jsonb, 'DIA', 'ALTA', 'SOLO_ALERTAR', 'Sintetica',
                        false, now())
                """,
                regla,
                "PZ-" + regla.toString().substring(0, 8));
        dsl.execute(
                """
                INSERT INTO cumplimiento.alerta_monitoreo_lft
                    (regla_monitoreo_id, usuario_id, detalle, severidad, estado, detectada_en)
                VALUES (?, ?, '{}'::jsonb, 'ALTA', 'ABIERTA', ?::timestamptz)
                """,
                regla,
                fixtura.usuario(),
                detectadaEn);
    }

    void atenderTodo() {
        comoRestaurador(
                """
                INSERT INTO cumplimiento.revision_periodica_kyc (usuario_id, fecha_programada, fecha_ejecutada, resultado, estado)
                SELECT usuario_id, proxima_revision, proxima_revision, 'RATIFICADA', 'EJECUTADA'
                  FROM cumplimiento.calificacion_riesgo_cliente""");
        comoRestaurador(
                "UPDATE cumplimiento.reclamo_cliente SET estado = 'RESPONDIDO', fecha_respuesta = plazo_respuesta");
        comoRestaurador("UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO'");
        comoRestaurador(
                "UPDATE cumplimiento.reporte_regulatorio SET estado = 'ENVIADO', aprobado_por = gen_random_uuid()");
        comoRestaurador("UPDATE cumplimiento.plan_continuidad SET proxima_prueba = proxima_prueba + 180");
        comoRestaurador("UPDATE cumplimiento.alerta_monitoreo_lft SET asignada_a = gen_random_uuid()");
    }

    /** Todas las filas de todo lo que tiene plazo, y cuantos avisos salieron. */
    String foto() {
        var foto = new StringBuilder();
        for (String tabla : TABLAS) {
            foto.append(dsl.fetchSingle(
                            "SELECT md5(coalesce(string_agg(t::text, '|' ORDER BY t.id), '')) FROM cumplimiento.%s t"
                                    .formatted(tabla))
                    .get(0, String.class));
        }
        return foto.append(dsl.fetchSingle("SELECT count(*) FROM cumplimiento.evento_dominio")
                        .get(0, Long.class))
                .toString();
    }

    void limpiar() {
        TABLAS.forEach(tabla -> comoRestaurador("DELETE FROM cumplimiento.%s".formatted(tabla)));
        comoRestaurador("DELETE FROM cumplimiento.catalogo_reporte_regulatorio WHERE codigo LIKE 'PZ-%'");
        comoRestaurador("UPDATE cumplimiento.catalogo_reporte_regulatorio SET activo = false");
        comoRestaurador("DELETE FROM cumplimiento.plazo_de_cumplimiento");
    }

    /** Sin disparadores ni claves foraneas: solo para armar y desarmar el escenario. */
    private void comoRestaurador(String sql) {
        dsl.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = 'replica'");
            t.dsl().execute(sql);
        });
    }
}
