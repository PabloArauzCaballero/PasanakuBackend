package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato.EntradaAceptacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-05 · F1.L4.M24 (R-AUD-16): la aceptacion de un contrato es append-only con el ROL REAL del servicio. */
class CU05AceptacionAppendOnlyTest extends BaseDeCumplimiento {

    private static final String BILLETERA = "BILLETERA";

    @BeforeEach
    void publicarTarifario() {
        fixtura.tarifarioPublicado();
    }

    @AfterEach
    void limpiar() {
        // La aceptacion es append-only: limpiar la base DE PRUEBA exige saltearse la barrera, solo aca y como
        // superusuario.
        dslFixtura.execute(
                "DO $$ BEGIN SET LOCAL session_replication_role = replica; DELETE FROM cumplimiento.aceptacion_contrato; END $$");
        dslFixtura.execute("DELETE FROM cumplimiento.contrato_adhesion");
        fixtura.borrarTarifarios();
    }

    @Test
    @DisplayName("rechaza: la aceptacion de un contrato no se edita ni se borra con el rol del servicio (R-AUD-16)")
    void aceptacionEsAppendOnly() {
        UUID contrato = fixtura.contrato(BILLETERA, 1, "VIGENTE");
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> contratoCU.ejecutar(
                new EntradaAceptacion(
                        ctx.usuarioId(),
                        contrato,
                        1,
                        Optional.empty(),
                        Optional.of("10.0.0.7"),
                        Optional.empty(),
                        List.of()),
                ctx));

        assertThatThrownBy(() -> transaccion.execute(e -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    return dsl.execute("UPDATE cumplimiento.aceptacion_contrato SET version_aceptada = 9");
                }))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> transaccion.execute(e -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    return dsl.execute("DELETE FROM cumplimiento.aceptacion_contrato");
                }))
                .hasMessageContaining("permission denied");
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE version_aceptada = 9"))
                .isZero();
    }
}
