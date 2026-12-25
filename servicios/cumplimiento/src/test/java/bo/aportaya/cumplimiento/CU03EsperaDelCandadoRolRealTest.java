package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 · REV-6 R6-12, con el ROL REAL del servicio ({@code svc_cumplimiento}): el caso de uso espera el candado
 * mientras otra conexion abre una vigente nueva, y su escritura NO se pierde. Datos sinteticos.
 */
class CU03EsperaDelCandadoRolRealTest extends EscenarioDeConcurrenciaPep {

    /**
     * Intercalado determinista de R6-12: una conexion propia (dueno de la base) toma el MISMO candado que
     * {@code vigenteParaCambiar}; el caso de uso entra, toma su instante y queda esperando; recien entonces la conexion
     * abre una vigente nueva con {@code clock_timestamp()} (posterior a la entrada del caso de uso) y confirma. Asi se
     * reproduce siempre «llego segundo y la vigente empieza despues de que entre», sin depender del azar.
     */
    private Throwable conVigenteAbiertaMientrasEspera(UUID persona, String nivel, String diligencia, Runnable casoDeUso)
            throws Exception {
        try (var conexion = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try (var tomar = conexion.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                tomar.setString(1, "calificacion_riesgo:" + persona);
                tomar.execute();
            }
            Future<?> enCurso = hilos.submit(casoDeUso);
            esperarQueEspere(conexion, enCurso);
            // Cerrar y abrir en DOS sentencias, como lo hace el repositorio: en una sola (CTE) el EXCLUDE veria las
            // dos filas a la vez.
            try (var cerrar = conexion.prepareStatement(
                    """
                    UPDATE cumplimiento.calificacion_riesgo_cliente SET vigente_hasta = clock_timestamp()
                     WHERE usuario_id = ? AND vigente_hasta IS NULL
                    """)) {
                cerrar.setObject(1, persona);
                cerrar.execute();
            }
            try (var abrir = conexion.prepareStatement(
                    """
                    INSERT INTO cumplimiento.calificacion_riesgo_cliente
                      (id, usuario_id, nivel, puntaje_total, nivel_dd_requerido, periodicidad_revision_meses,
                       vigente_desde, proxima_revision, es_automatica, motivo_cambio)
                    VALUES (gen_random_uuid(), ?, ?, 0, ?, 6, clock_timestamp(), current_date + 180, false,
                            'Analista simultaneo (sintetico)')
                    """)) {
                abrir.setObject(1, persona);
                abrir.setString(2, nivel);
                abrir.setString(3, diligencia);
                abrir.execute();
            }
            conexion.commit();
            try {
                enCurso.get(60, TimeUnit.SECONDS);
                return null;
            } catch (java.util.concurrent.ExecutionException e) {
                return e.getCause();
            }
        }
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, la persona se declara PEP y espera mientras un analista abre otra vigente: la declaracion NO se pierde")
    void declaracionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

        Throwable falla = conVigenteAbiertaMientrasEspera(
                persona.usuarioId(),
                "MEDIO",
                "AMPLIADA",
                () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)));

        assertThat(falla).isNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND es_pep",
                        persona.usuarioId()))
                .isEqualTo(1);
        // Sobre lo que dejo el analista (MEDIO/AMPLIADA), la declaracion sube: ALTO/REFORZADA.
        assertThat(vigente(persona.usuarioId())).isEqualTo("ALTO/REFORZADA");
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, el analista (CU-02) espera mientras se abre otra vigente: su elevacion NO se pierde")
    void elevacionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

        Throwable falla = conVigenteAbiertaMientrasEspera(
                persona.usuarioId(),
                "MEDIO",
                "ESTANDAR",
                () -> comoServicio(() -> diligenciaCU.ejecutar(
                        elevacion(persona.usuarioId(), "AMPLIADA", PAPELES_AMPLIADA),
                        ComoElServicio.operador(analista()))));

        assertThat(falla).isNull();
        assertThat(vigente(persona.usuarioId())).isEqualTo("MEDIO/AMPLIADA");
    }
}
