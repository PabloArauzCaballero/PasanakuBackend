package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.IndicadoresDeCumplimiento;
import bo.aportaya.cumplimiento.infraestructura.IndicadoresDeCumplimientoRepositorio;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · cumplimiento. Datos sinteticos. */
class CUIndicadoresDeCumplimientoTest extends BaseDeIndicadoresDeCumplimiento {

    private final IndicadoresDeCumplimiento calculador =
            new IndicadoresDeCumplimiento(new IndicadoresDeCumplimientoRepositorio(), Reloj.delSistema());

    private static OffsetDateTime a(String instante) {
        return OffsetDateTime.parse(instante + "-04:00");
    }

    @Test
    @DisplayName("alertas abiertas: la cerrada despues del cierre todavia cuenta, la cerrada antes no")
    void alertas() {
        var antes = valor(calcular(calculador, "1971-01-31"), "ALERTAS_ABIERTAS");
        UUID regla = gobiernoFixtura.reglaDeMonitoreo(corto("RM"), "ALTA", true);
        UUID usuario = fixtura.usuario();
        gobiernoFixtura.alerta(regla, usuario, "ALTA", "10.00", a("1971-01-10T10:00:00"));
        UUID despues = gobiernoFixtura.alerta(regla, usuario, "BAJA", "10.00", a("1971-01-10T10:00:00"));
        UUID enPlazo = gobiernoFixtura.alerta(regla, usuario, "BAJA", "10.00", a("1971-01-10T10:00:00"));
        cerrarAlerta(despues, "1971-02-05T10:00:00-04:00");
        cerrarAlerta(enPlazo, "1971-01-20T10:00:00-04:00");

        var despuesDe = valor(calcular(calculador, "1971-01-31"), "ALERTAS_ABIERTAS");

        assertThat(despuesDe.subtract(antes)).isEqualByComparingTo("2");
        assertThat(despuesDe)
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT count(*)::numeric FROM cumplimiento.alerta_monitoreo_lft
                         WHERE detectada_en < '1971-02-01T00:00:00-04:00'
                           AND (cerrada_en >= '1971-02-01T00:00:00-04:00'
                                OR (cerrada_en IS NULL AND estado NOT IN ('DESCARTADA', 'ESCALADA')))
                        """));
        // La base se comparte: las bandejas de CU44 no tienen que ver estas alertas.
        dslFixtura.execute("DELETE FROM cumplimiento.alerta_monitoreo_lft WHERE usuario_id = ?", usuario);
    }

    private void cerrarAlerta(UUID id, String cuando) {
        dslFixtura.execute(
                """
                UPDATE cumplimiento.alerta_monitoreo_lft
                   SET estado = 'DESCARTADA', conclusion = 'Descartada en una prueba de tableros', cerrada_en = ?::timestamptz
                 WHERE id = ?
                """,
                cuando,
                id);
    }

    private void caso(String plazo, String cerrado) {
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.caso_investigacion_lft
                    (id, codigo, usuario_id, analista_id, origen, estado, prioridad, resumen, abierto_en, plazo_limite,
                     cerrado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, 'ALERTA', ?, 'MEDIA', 'Caso de prueba de tableros',
                        '1972-01-02T10:00:00-04:00', ?::timestamptz, ?::timestamptz)
                """,
                corto("C"),
                fixtura.usuario(),
                fixtura.usuario(),
                cerrado == null ? "ABIERTO" : "CERRADO",
                plazo,
                cerrado);
    }

    @Test
    @DisplayName("casos fuera de plazo: solo los vencidos al cierre que seguian abiertos")
    void casos() {
        var antes = valor(calcular(calculador, "1972-01"), "CASOS_FUERA_DE_PLAZO");

        caso("1972-01-15T10:00:00-04:00", null);
        caso("1972-03-15T10:00:00-04:00", null);
        caso("1972-01-15T10:00:00-04:00", "1972-01-20T10:00:00-04:00");

        var despues = valor(calcular(calculador, "1972-01"), "CASOS_FUERA_DE_PLAZO");
        assertThat(despues.subtract(antes)).isEqualByComparingTo("1");
        assertThat(despues)
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT count(*)::numeric FROM cumplimiento.caso_investigacion_lft
                         WHERE abierto_en < '1972-02-01T00:00:00-04:00' AND plazo_limite < '1972-02-01T00:00:00-04:00'
                           AND (cerrado_en >= '1972-02-01T00:00:00-04:00'
                                OR (cerrado_en IS NULL AND estado <> 'CERRADO'))
                        """));
    }

    @Test
    @DisplayName("coincidencias: es una foto de hoy; un periodo viejo sale SIN_HISTORIA")
    void coincidencias() {
        String ayer = LocalDate.now(ZoneId.of("America/La_Paz")).minusDays(1).toString();
        var antes = valor(calcular(calculador, ayer), "COINCIDENCIAS_SIN_REVISAR");
        UUID lista = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.lista_restrictiva_externa (id, nombre_lista, version, fecha_actualizacion, registros)
                VALUES (?, ?, '1', current_date, 1)
                """,
                lista,
                corto("L"));
        for (String estado : new String[] {"PENDIENTE", "FALSO_POSITIVO"}) {
            dslFixtura.execute(
                    """
                    INSERT INTO cumplimiento.coincidencia_lista (id, lista_id, usuario_id, nombre_coincidente,
                        puntaje_similitud, estado)
                    VALUES (gen_random_uuid(), ?, ?, 'Nombre Sintetico', 0.9000, ?)
                    """,
                    lista,
                    fixtura.usuario(),
                    estado);
        }

        var despues = valor(calcular(calculador, ayer), "COINCIDENCIAS_SIN_REVISAR");
        assertThat(despues.subtract(antes)).isEqualByComparingTo("1");
        assertThat(despues)
                .isEqualByComparingTo(
                        directo(
                                """
                SELECT count(*)::numeric FROM cumplimiento.coincidencia_lista
                WHERE revisada_en IS NULL
                AND estado NOT IN ('CONFIRMADA', 'FALSO_POSITIVO')
                """));
        var viejo = de(calcular(calculador, "2001-01"), "COINCIDENCIAS_SIN_REVISAR");
        assertThat(viejo.indicador().valor()).isNull();
        assertThat(viejo.indicador().motivo()).isEqualTo(Motivo.SIN_HISTORIA);
    }

    private void reporte(UUID catalogo, String limite, String envio, String estadoEnvio) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.reporte_regulatorio
                    (id, catalogo_reporte_id, periodo, fecha_corte, estado, cantidad_registros, reporte_en_cero,
                     monto_total, fecha_limite)
                VALUES (?, ?, ?, ?::date, 'GENERADO', 0, true, 0, ?::date)
                """,
                id,
                catalogo,
                "P" + SufijoUnico.nuevo(),
                limite,
                limite);
        if (envio != null) {
            dslFixtura.execute(
                    """
                    INSERT INTO cumplimiento.envio_regulatorio
                        (id, reporte_regulatorio_id, organismo, canal, fecha_envio, estado)
                    VALUES (gen_random_uuid(), ?, 'UIF', 'PORTAL_WEB', ?::timestamptz, ?)
                    """,
                    id,
                    envio,
                    estadoEnvio);
        }
    }

    @Test
    @DisplayName("reportes en plazo: tarde, sin enviar y rechazado no cuentan; el ROS no entra ni como cantidad")
    void reportes() {
        UUID mensual = uif.catalogoDeReporte(corto("T"), "UIF", 15);
        var ros = dslFixtura.fetchOptional(
                "SELECT id FROM cumplimiento.catalogo_reporte_regulatorio WHERE codigo = 'ROS'");
        UUID sospechosas = ros.map(f -> f.get(0, UUID.class)).orElseGet(() -> uif.catalogoDeReporte("ROS", "UIF", 0));
        reporte(mensual, "2172-01-15", "2172-01-15T23:00:00-04:00", "ACEPTADO");
        reporte(mensual, "2172-01-16", "2172-01-10T10:00:00-04:00", "ENVIADO");
        reporte(mensual, "2172-01-17", "2172-01-18T10:00:00-04:00", "ACEPTADO");
        reporte(mensual, "2172-01-18", "2172-01-10T10:00:00-04:00", "RECHAZADO");
        reporte(mensual, "2172-01-19", null, null);
        reporte(sospechosas, "2172-01-20", "2172-01-10T10:00:00-04:00", "ACEPTADO");

        var c = de(calcular(calculador, "2172-01"), "REPORTES_EN_PLAZO");

        assertThat(c.indicador().denominador()).isEqualByComparingTo("5");
        assertThat(c.indicador().numerador()).isEqualByComparingTo("2");
        assertThat(c.indicador().valor())
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT round(100.0 * count(DISTINCT e.reporte_regulatorio_id) / count(DISTINCT r.id), 2)
                          FROM cumplimiento.reporte_regulatorio r
                          JOIN cumplimiento.catalogo_reporte_regulatorio k
                            ON k.id = r.catalogo_reporte_id AND k.codigo <> 'ROS'
                          LEFT JOIN cumplimiento.envio_regulatorio e
                            ON e.reporte_regulatorio_id = r.id AND e.estado IN ('ENVIADO', 'ACEPTADO')
                           AND e.fecha_envio < (r.fecha_limite + 1)::timestamp AT TIME ZONE 'America/La_Paz'
                         WHERE r.fecha_limite >= '2172-01-01' AND r.fecha_limite < '2172-02-01'
                        """));
    }

    @Test
    @DisplayName("capacitaciones: cuentan las aprobadas del periodo; sin ninguna no hay valor")
    void capacitaciones() {
        for (boolean aprobada : new boolean[] {true, true, false}) {
            dslFixtura.execute(
                    """
                    INSERT INTO cumplimiento.capacitacion_cumplimiento
                        (id, usuario_id, tema, modalidad, horas, fecha, aprobada, periodo)
                    VALUES (gen_random_uuid(), ?, 'Prevencion', 'VIRTUAL', 2, DATE '2174-03-10', ?, '2174')
                    """,
                    fixtura.usuario(),
                    aprobada);
        }

        assertThat(valor(calcular(calculador, "2174-03"), "CAPACITACIONES_APROBADAS"))
                .isEqualByComparingTo("2")
                .isEqualByComparingTo(
                        directo(
                                """
                SELECT count(*)::numeric FROM cumplimiento.capacitacion_cumplimiento
                WHERE aprobada IS TRUE
                AND fecha >= '2174-03-01'
                AND fecha < '2174-04-01'
                """));
        assertThat(de(calcular(calculador, "1980-01"), "CAPACITACIONES_APROBADAS")
                        .indicador()
                        .motivo())
                .isEqualTo(Motivo.SIN_DATOS);
    }
}
