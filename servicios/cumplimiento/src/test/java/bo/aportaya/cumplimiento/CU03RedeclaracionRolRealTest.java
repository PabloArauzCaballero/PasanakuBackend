package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 · REV-6 R6-13, con el ROL REAL del servicio ({@code svc_cumplimiento}): las re-declaraciones de
 * beneficiarios finales que compiten por el candado no se pierden y dejan una sola foto vigente. Datos sinteticos.
 */
class CU03RedeclaracionRolRealTest extends EscenarioDeConcurrenciaPep {

    /** Fotos de beneficiarios de la persona: "vigentes/total". */
    private String fotos(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*) FILTER (WHERE sustituido_en IS NULL) || '/' || count(*)
                          FROM cumplimiento.beneficiario_final WHERE usuario_id = ?
                        """,
                        persona)
                .get(0, String.class);
    }

    private static EntradaDeclaracion conUnBeneficiario(UUID usuario, String nombre) {
        return new EntradaDeclaracion(
                usuario,
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(new bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal(
                        nombre, "0000021", false, Optional.empty())));
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-13 · con svc_cumplimiento, la re-declaracion que espera el candado sustituye filas registradas DESPUES de que empezo: no se pierde")
    void redeclaracionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(conUnBeneficiario(persona.usuarioId(), "Primera"), persona));
        var redeclaracion = conUnBeneficiario(persona.usuarioId(), "Tercera");

        Throwable falla;
        try (var conexion = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try (var tomar = conexion.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                tomar.setString(1, "beneficiario_final:" + persona.usuarioId());
                tomar.execute();
            }
            // La re-declaracion EMPIEZA ahora (su now() queda fijo) y se queda esperando el candado.
            Future<?> enCurso = hilos.submit(() -> comoServicio(() -> pepCU.ejecutar(redeclaracion, persona)));
            esperarQueEspere(conexion, enCurso);
            // Otra re-declaracion «gano»: sustituye lo vigente y registra su foto con la hora REAL, posterior.
            try (var otra = conexion.prepareStatement(
                    """
                    UPDATE cumplimiento.beneficiario_final SET sustituido_en = clock_timestamp()
                     WHERE usuario_id = ? AND sustituido_en IS NULL
                    """)) {
                otra.setObject(1, persona.usuarioId());
                otra.execute();
            }
            try (var otra = conexion.prepareStatement(
                    """
                    INSERT INTO cumplimiento.beneficiario_final
                      (id, usuario_id, nombre, documento, porcentaje_participacion, tipo_control, registrado_en)
                    VALUES (gen_random_uuid(), ?, 'Segunda', '0000022', 0, 'PARTICIPACION_ACCIONARIA', clock_timestamp())
                    """)) {
                otra.setObject(1, persona.usuarioId());
                otra.execute();
            }
            conexion.commit();
            try {
                enCurso.get(60, TimeUnit.SECONDS);
                falla = null;
            } catch (java.util.concurrent.ExecutionException e) {
                falla = e.getCause();
            }
        }

        assertThat(falla).isNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(2);
        assertThat(fotos(persona.usuarioId())).isEqualTo("1/3");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT nombre FROM cumplimiento.beneficiario_final WHERE usuario_id = ? AND sustituido_en IS NULL",
                                persona.usuarioId())
                        .get(0, String.class))
                .isEqualTo("Tercera");
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-13 · con svc_cumplimiento, dos re-declaraciones simultaneas (x20): ninguna falla, ninguna se pierde, queda una sola foto vigente")
    void dosRedeclaracionesSimultaneas() throws Exception {
        for (int i = 0; i < 20; i++) {
            ContextoSesion persona = contexto();
            comoServicio(() -> pepCU.ejecutar(conUnBeneficiario(persona.usuarioId(), "Primera"), persona));
            var una = conUnBeneficiario(persona.usuarioId(), "Una");
            var otra = conUnBeneficiario(persona.usuarioId(), "Otra");

            var fallas = aLaVez(
                    () -> comoServicio(() -> pepCU.ejecutar(una, persona)),
                    () -> comoServicio(() -> pepCU.ejecutar(otra, persona)));

            assertThat(fallas).as("repeticion %d", i).isEmpty();
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                            persona.usuarioId()))
                    .as("repeticion %d: ninguna declaracion se pierde", i)
                    .isEqualTo(3);
            assertThat(fotos(persona.usuarioId())).as("repeticion %d", i).isEqualTo("1/3");
        }
    }
}
