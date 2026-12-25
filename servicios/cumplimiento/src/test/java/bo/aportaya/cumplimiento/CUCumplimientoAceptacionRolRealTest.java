package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato.EntradaAceptacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M08 · la aceptacion de contrato es de LECTURA para el titular, con el ROL REAL del servicio ({@code svc_cumplimiento},
 * RLS forzada) y {@code app.rol=PARTICIPANTE}. La escritura la hace el servicio como sistema (CU-05). Datos sinteticos.
 */
class CUCumplimientoAceptacionRolRealTest extends BaseDeCumplimiento {

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    @AfterEach
    void limpiar() {
        // La aceptacion es append-only (R-AUD-16): la limpieza de la prueba la saltea igual que
        // CU05AceptacionAppendOnlyTest.
        dslFixtura.execute(
                "DO $$ BEGIN SET LOCAL session_replication_role = replica; DELETE FROM cumplimiento.aceptacion_contrato; END $$");
        dslFixtura.execute("DELETE FROM cumplimiento.contrato_adhesion");
        fixtura.borrarTarifarios();
    }

    @Test
    @DisplayName(
            "F1.L4.M08 · con svc_cumplimiento y app.rol=PARTICIPANTE, el titular lee su aceptacion de contrato y no la escribe")
    void elTitularLeeSuAceptacionYNoLaEscribe() {
        fixtura.tarifarioPublicado();
        UUID contrato = fixtura.contrato("BILLETERA", 3, "VIGENTE");
        ContextoSesion ctx = contexto();
        comoServicio(() -> contratoCU.ejecutar(EntradaAceptacion.simple(ctx.usuarioId(), contrato, 3), ctx));

        int leidas = transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            dsl.fetch(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                    ctx.usuarioId().toString());
            return dsl.fetchValue(
                                    "SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE usuario_id = ?",
                                    ctx.usuarioId())
                            instanceof Number n
                    ? n.intValue()
                    : -1;
        });
        assertThat(leidas).as("lee su aceptacion").isEqualTo(1);

        // F1.L4.M24 (R-AUD-16): la aceptacion es append-only; el rol del servicio ni siquiera tiene UPDATE, asi que el
        // titular no la reescribe por ningun camino (es mas fuerte que la politica de fila de F1.L4.M08).
        assertThatThrownBy(() -> transaccion.execute(e -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    dsl.fetch(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                            ctx.usuarioId().toString());
                    return dsl.execute(
                            "UPDATE cumplimiento.aceptacion_contrato SET version_aceptada = 9 WHERE usuario_id = ?",
                            ctx.usuarioId());
                }))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> transaccion.execute(e -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    dsl.fetch(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                            ctx.usuarioId().toString());
                    return dsl.execute(
                            """
                            INSERT INTO cumplimiento.aceptacion_contrato (contrato_adhesion_id, usuario_id,
                            version_aceptada, hash_evidencia, aceptado_en)
                            VALUES (?, ?, 3, repeat('a', 64), now())
                            """,
                            contrato,
                            ctx.usuarioId());
                }))
                .hasMessageContaining("row-level security");
    }
}
