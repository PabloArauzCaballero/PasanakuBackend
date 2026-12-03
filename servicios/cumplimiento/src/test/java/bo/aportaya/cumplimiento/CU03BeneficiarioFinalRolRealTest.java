package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-08 · {@code cumplimiento.beneficiario_final} NO se puede borrar con el rol de produccion.
 *
 * <p>Es una declaracion de debida diligencia: R-AUD-08 (Ley 393) prohibe depurarla antes de su fecha de
 * conservacion. Por eso {@code svc_cumplimiento} no recibe DELETE sobre ella (esta en NO_BORRABLES de
 * {@code scripts/generar_ddl.py}: el guardia impide darsela y el DELETE se revoca explicito), y {@code DeclaracionPepRepositorio.reemplazarBeneficiarios}
 * —que hoy borra y reinserta— queda registrado para rediseño con vigencia. Esta prueba fija la proteccion: si
 * alguien concede el borrado sin rediseñar, se pone roja.
 */
class CU03BeneficiarioFinalRolRealTest extends BaseDeCumplimiento {

    @Test
    @DisplayName("rls: El rol real del servicio no tiene DELETE sobre beneficiario_final (R-AUD-08)")
    void elRolRealNoTienePermisoDeBorrado() {
        assertThat(dslFixtura.fetchValue(
                        "SELECT has_table_privilege('svc_cumplimiento', 'cumplimiento.beneficiario_final', 'DELETE')"))
                .isEqualTo(false);
    }

    @Test
    @DisplayName(
            "rls: Dado un beneficiario final declarado · Cuando el rol real del servicio intenta borrarlo · Entonces la base"
                    + " lo rechaza y la fila sigue")
    void laBaseRechazaElBorradoYLaDeclaracionSigue() {
        ContextoSesion ctx = contexto();
        UUID beneficiario = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.beneficiario_final
                    (id, usuario_id, nombre, documento, porcentaje_participacion, tipo_control)
                VALUES (?, ?, 'Beneficiaria de prueba', 'E-0000', 0, 'PARTICIPACION_ACCIONARIA')
                """,
                beneficiario,
                ctx.usuarioId());

        String error = rechazaLaBase(
                ("SET LOCAL ROLE svc_cumplimiento; SELECT set_config('app.rol', 'sistema', true);"
                                + " DELETE FROM cumplimiento.beneficiario_final WHERE id = '%s'")
                        .formatted(beneficiario));

        assertThat(error).contains("permission denied for table beneficiario_final");
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.beneficiario_final WHERE id = ?", beneficiario))
                .isEqualTo(1);
    }
}
