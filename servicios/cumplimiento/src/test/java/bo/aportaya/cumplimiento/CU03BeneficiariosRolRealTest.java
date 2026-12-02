package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 · B-27: {@code beneficiario_final} se SUSTITUYE, no se borra (R-AUD-08, Ley 393, 10 anios). Con el ROL REAL del
 * servicio ({@code svc_cumplimiento}, sin DELETE, RLS forzada: tabla reservada a privilegiado y sistema). Datos
 * sinteticos.
 */
class CU03BeneficiariosRolRealTest extends BaseDeCumplimiento {

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    /** Lo que ve el servicio con el contexto dado (rol real y politica de fila). */
    private static int contarComo(String app, UUID usuario, String consulta, Object... parametros) {
        return comoServicio(() -> {
            dsl.execute(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', ?, true)",
                    usuario.toString(),
                    app);
            return dsl.fetchOne(consulta, parametros).get(0, Integer.class);
        });
    }

    private static BeneficiarioFinal beneficiario(String nombre, String documento) {
        return new BeneficiarioFinal(nombre, documento, false, Optional.empty());
    }

    private static EntradaDeclaracion noPepCon(UUID usuario, List<BeneficiarioFinal> beneficiarios) {
        return new EntradaDeclaracion(
                usuario, false, Optional.empty(), Optional.empty(), Optional.empty(), beneficiarios);
    }

    private List<String> vigentes(UUID persona) {
        return dslFixtura
                .fetch(
                        "SELECT nombre FROM cumplimiento.beneficiario_final WHERE usuario_id = ? AND sustituido_en IS NULL ORDER BY nombre",
                        persona)
                .getValues("nombre", String.class);
    }

    private List<String> sustituidos(UUID persona) {
        return dslFixtura
                .fetch(
                        "SELECT nombre FROM cumplimiento.beneficiario_final WHERE usuario_id = ? AND sustituido_en IS NOT NULL ORDER BY nombre",
                        persona)
                .getValues("nombre", String.class);
    }

    @Test
    @DisplayName("rls: B-27 · con svc_cumplimiento, la primera declaracion deja sus beneficiarios vigentes")
    void primeraDeclaracion() {
        ContextoSesion persona = contexto();

        comoServicio(() -> pepCU.ejecutar(
                noPepCon(
                        persona.usuarioId(),
                        List.of(
                                beneficiario("Beneficiaria Uno", "0000011"),
                                beneficiario("Beneficiario Dos", "0000012"))),
                persona));

        assertThat(vigentes(persona.usuarioId())).containsExactly("Beneficiaria Uno", "Beneficiario Dos");
        assertThat(sustituidos(persona.usuarioId())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un usuario con beneficiarios finales ya declarados · Cuando vuelve a declarar su estructura de control · Entonces los beneficiarios anteriores quedan sustituidos y se conservan · Y solo los nuevos quedan vigentes")
    void redeclararConservaElHistorial() {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(
                noPepCon(
                        persona.usuarioId(),
                        List.of(
                                beneficiario("Beneficiaria Uno", "0000011"),
                                beneficiario("Beneficiario Dos", "0000012"))),
                persona));

        comoServicio(() -> pepCU.ejecutar(
                noPepCon(persona.usuarioId(), List.of(beneficiario("Beneficiaria Tres", "0000013"))), persona));

        // La foto nueva es la unica vigente; la anterior sigue ahi, marcada, como evidencia.
        assertThat(vigentes(persona.usuarioId())).containsExactly("Beneficiaria Tres");
        assertThat(sustituidos(persona.usuarioId())).containsExactly("Beneficiaria Uno", "Beneficiario Dos");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rls: B-27 · con svc_cumplimiento, re-declarar SIN beneficiarios deja cero vigentes y conserva los anteriores")
    void redeclararSinBeneficiarios() {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(
                noPepCon(persona.usuarioId(), List.of(beneficiario("Beneficiaria Uno", "0000011"))), persona));

        comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(persona.usuarioId()), persona));

        assertThat(vigentes(persona.usuarioId())).isEmpty();
        assertThat(sustituidos(persona.usuarioId())).containsExactly("Beneficiaria Uno");
    }

    @Test
    @DisplayName(
            "rls: B-27 · con svc_cumplimiento, el sistema lee solo las vigentes y una persona no ve los beneficiarios de otra")
    void lecturaDeVigentesYAislamiento() {
        ContextoSesion titular = contexto();
        ContextoSesion otra = contexto();
        comoServicio(() -> pepCU.ejecutar(
                noPepCon(titular.usuarioId(), List.of(beneficiario("Beneficiaria Uno", "0000011"))), titular));
        comoServicio(() -> pepCU.ejecutar(
                noPepCon(titular.usuarioId(), List.of(beneficiario("Beneficiario Dos", "0000012"))), titular));
        String vigentesDe =
                "SELECT count(*)::int FROM cumplimiento.beneficiario_final WHERE usuario_id = ? AND sustituido_en IS NULL";
        String todosDe = "SELECT count(*)::int FROM cumplimiento.beneficiario_final WHERE usuario_id = ?";

        // El servicio, como sistema: una vigente de dos guardadas.
        assertThat(contarComo("sistema", titular.usuarioId(), vigentesDe, titular.usuarioId()))
                .isEqualTo(1);
        assertThat(contarComo("sistema", titular.usuarioId(), todosDe, titular.usuarioId()))
                .isEqualTo(2);
        // Otra persona, con su sesion PARTICIPANTE: no ve nada del titular (tabla reservada: ni siquiera el titular la
        // lee; lo que cumplimiento sabe de alguien no se le muestra).
        assertThat(contarComo("PARTICIPANTE", otra.usuarioId(), todosDe, titular.usuarioId()))
                .isZero();
        assertThat(contarComo("PARTICIPANTE", titular.usuarioId(), todosDe, titular.usuarioId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un beneficiario_final ya sustituido · Cuando alguien intenta modificarlo o borrarlo · Entonces la base lo rechaza y la fila se conserva")
    void filaSustituidaInmutable() {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(
                noPepCon(persona.usuarioId(), List.of(beneficiario("Beneficiaria Uno", "0000011"))), persona));
        comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(persona.usuarioId()), persona));

        assertThatThrownBy(() -> comoServicio(() -> {
                    dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
                    return dsl.execute(
                            "UPDATE cumplimiento.beneficiario_final SET sustituido_en = NULL WHERE usuario_id = ?",
                            persona.usuarioId());
                }))
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("R-AUD-08");
        assertThatThrownBy(() -> comoServicio(() -> {
                    dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
                    return dsl.execute(
                            "DELETE FROM cumplimiento.beneficiario_final WHERE usuario_id = ?", persona.usuarioId());
                }))
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("permission denied");
        assertThat(sustituidos(persona.usuarioId())).containsExactly("Beneficiaria Uno");
    }
}
