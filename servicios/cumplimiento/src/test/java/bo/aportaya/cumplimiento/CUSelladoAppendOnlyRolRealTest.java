package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M24 · IDCU-DATOS-047 — con el ROL REAL del servicio ({@code svc_cumplimiento}): la aceptacion de contrato y el
 * envio regulatorio son append-only (UPDATE y DELETE rechazados), y un reporte ENVIADO o un caso LFT CERRADO quedan
 * sellados, pero siguen avanzando mientras estan vivos. Datos sinteticos; las filas se siembran como superusuario con las
 * FK apagadas (replica) porque lo que se prueba es la barrera de la base, no el flujo de negocio.
 */
class CUSelladoAppendOnlyRolRealTest extends BaseDeCumplimiento {

    private static <T> T comoServicio(Supplier<T> sentencia) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            // El contexto de sistema que fija Datos.comoSistema: sin el, la politica de fila no deja ver la fila.
            dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
            return sentencia.get();
        });
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  DELETE FROM cumplimiento.aceptacion_contrato; DELETE FROM cumplimiento.envio_regulatorio;
                  DELETE FROM cumplimiento.reporte_regulatorio; DELETE FROM cumplimiento.caso_investigacion_lft;
                END $$""");
    }

    private UUID sembrarAceptacion() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  INSERT INTO cumplimiento.aceptacion_contrato (id, contrato_adhesion_id, usuario_id, version_aceptada,
                                                                hash_evidencia, aceptado_en)
                  VALUES ('%s', gen_random_uuid(), gen_random_uuid(), 1, repeat('a', 64), now());
                END $$"""
                        .formatted(id));
        return id;
    }

    private UUID sembrarReporte(String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  INSERT INTO cumplimiento.reporte_regulatorio (id, catalogo_reporte_id, periodo, fecha_corte, estado, cantidad_registros,
                                                                generado_por, revisado_por, aprobado_por, fecha_limite)
                  VALUES ('%s', gen_random_uuid(), '2026-11', current_date, '%s', 3,
                          gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), current_date + 10);
                END $$"""
                        .formatted(id, estado));
        return id;
    }

    private UUID sembrarCaso(String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  INSERT INTO cumplimiento.caso_investigacion_lft (id, codigo, usuario_id, analista_id, origen, estado,
                                                                   prioridad, resumen, plazo_limite)
                  VALUES ('%s', 'T-%s', gen_random_uuid(), gen_random_uuid(), 'ALERTA', '%s', 'MEDIA',
                          'caso sintetico', now() + interval '10 days');
                END $$"""
                        .formatted(id, id.toString().substring(0, 8), estado));
        return id;
    }

    @Test
    @DisplayName(
            "Dado el rol svc_cumplimiento · Cuando intenta UPDATE o DELETE sobre una aceptacion de contrato · Entonces la base lo rechaza")
    void aceptacionAppendOnly() {
        UUID id = sembrarAceptacion();

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE cumplimiento.aceptacion_contrato SET version_aceptada = 2 WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("DELETE FROM cumplimiento.aceptacion_contrato WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE id = ?", id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un envio regulatorio · Cuando el rol del servicio intenta UPDATE o DELETE · Entonces se rechaza; el INSERT sigue permitido")
    void envioAppendOnly() {
        UUID id = UUID.randomUUID();
        UUID reporte = sembrarReporte("APROBADO");
        comoServicio(() -> dsl.execute(
                """
                INSERT INTO cumplimiento.envio_regulatorio (id, reporte_regulatorio_id, organismo, canal, fecha_envio,
                                                            estado, reintentos)
                VALUES (?, ?, 'UIF', 'PORTAL_WEB', now(), 'ENVIADO', 0)
                """,
                id,
                reporte));
        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("UPDATE cumplimiento.envio_regulatorio SET reintentos = 3 WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() ->
                        comoServicio(() -> dsl.execute("DELETE FROM cumplimiento.envio_regulatorio WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
    }

    @Test
    @DisplayName(
            "Dado un reporte GENERADO · Cuando avanza a APROBADO y a ENVIADO · Entonces se acepta; ya ENVIADO, UPDATE y DELETE se rechazan")
    void reporteSelladoDesdeEnviado() {
        UUID id = sembrarReporte("GENERADO");

        comoServicio(
                () -> dsl.execute("UPDATE cumplimiento.reporte_regulatorio SET estado = 'APROBADO' WHERE id = ?", id));
        comoServicio(
                () -> dsl.execute("UPDATE cumplimiento.reporte_regulatorio SET estado = 'ENVIADO' WHERE id = ?", id));

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE cumplimiento.reporte_regulatorio SET cantidad_registros = 9 WHERE id = ?", id)))
                .hasMessageContaining("R-AUD-16");
        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("DELETE FROM cumplimiento.reporte_regulatorio WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reporte_regulatorio WHERE id = ? AND estado = 'ENVIADO'",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un caso LFT EN_ANALISIS · Cuando se cierra y luego se intenta reescribir su decision · Entonces el cierre pasa y la reescritura la rechaza la base")
    void casoLftSelladoDesdeCerrado() {
        UUID id = sembrarCaso("EN_ANALISIS");

        comoServicio(() -> dsl.execute(
                "UPDATE cumplimiento.caso_investigacion_lft SET estado = 'CERRADO', decision = 'DESCARTAR', cerrado_en = now() WHERE id = ?",
                id));

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE cumplimiento.caso_investigacion_lft SET decision = 'REPORTAR' WHERE id = ?", id)))
                .hasMessageContaining("R-AUD-16");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.caso_investigacion_lft WHERE id = ? AND decision = 'DESCARTAR'",
                        id))
                .isEqualTo(1);
    }
}
