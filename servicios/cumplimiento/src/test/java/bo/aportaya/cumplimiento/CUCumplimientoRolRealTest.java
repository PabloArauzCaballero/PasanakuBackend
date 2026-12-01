package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato.EntradaAceptacion;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · los caminos de cumplimiento que dispara la PERSONA (permiso PARTICIPANTE en el contrato HTTP), con
 * el ROL REAL del servicio ({@code svc_cumplimiento}, RLS forzada). El resto de las pruebas del servicio corre como el
 * dueno de la base, que ignora politicas de fila y GRANT. Datos sinteticos.
 */
class CUCumplimientoRolRealTest extends BaseDeCumplimiento {

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM cumplimiento.aceptacion_contrato");
        dslFixtura.execute("DELETE FROM cumplimiento.contrato_adhesion");
        fixtura.borrarTarifarios();
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, la persona acepta el contrato de adhesion vigente (CU-05)")
    void aceptarContratoConElRolReal() {
        fixtura.tarifarioPublicado();
        UUID contrato = fixtura.contrato("BILLETERA", 3, "VIGENTE");
        ContextoSesion ctx = contexto();

        var salida =
                comoServicio(() -> contratoCU.ejecutar(EntradaAceptacion.simple(ctx.usuarioId(), contrato, 3), ctx));
        var estado = comoServicio(() -> contratoCU.estadoDe(ctx.usuarioId(), "BILLETERA", ctx));

        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE id = ? AND usuario_id = ?",
                        salida.aceptacionId(),
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(estado.alDia()).isTrue();
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, la persona declara que no es PEP (CU-03) y queda su calificacion")
    void declararNoPepConElRolReal() {
        ContextoSesion ctx = contexto();

        var salida = comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));

        assertThat(salida.exigeDiligenciaReforzada()).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND NOT es_pep",
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "EJEC-6 · con svc_cumplimiento, la persona declara ser PEP nacional (CU-03) y su diligencia sube a REFORZADA")
    void declararPepConElRolReal() {
        ContextoSesion ctx = contexto();
        var entrada = new EntradaDeclaracion(
                ctx.usuarioId(),
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of(new BeneficiarioFinal("Beneficiaria Sintetica", "0000001", false, Optional.empty())));

        var salida = comoServicio(() -> pepCU.ejecutar(entrada, ctx));

        assertThat(salida.exigeDiligenciaReforzada()).isTrue();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.beneficiario_final WHERE usuario_id = ?",
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND tipo = 'REFORZADA'",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, nadie declara PEP POR OTRA persona: la politica de fila lo rechaza")
    void declararPorOtraPersonaSeRechazaConElRolReal() {
        ContextoSesion atacante = contexto();
        UUID victima = fixtura.usuario();

        assertThatThrownBy(() -> comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(victima), atacante)))
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("row-level security policy");
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?", victima))
                .isZero();
    }
}
