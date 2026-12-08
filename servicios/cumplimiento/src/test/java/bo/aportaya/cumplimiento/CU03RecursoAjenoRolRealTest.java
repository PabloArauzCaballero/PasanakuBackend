package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.RecursoAjeno;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D4 (Pablo, 2026-12-08) · cierra {@code ejec6-rls-otros-servicios} H6.S4.M4, con el ROL REAL del servicio
 * ({@code svc_cumplimiento}) y PostgreSQL real. CU-03 sobre una persona ajena, sin ser privilegiado, es un recurso
 * ajeno: {@link RecursoAjeno} (404 sin codigo nuevo en la web), y no queda NADA escrito. Datos sinteticos.
 */
class CU03RecursoAjenoRolRealTest extends EscenarioDeConcurrenciaPep {

    private int declaraciones(UUID persona) {
        return ((Number) dslFixtura
                        .fetchOne("SELECT count(*) FROM cumplimiento.declaracion_pep WHERE usuario_id = ?", persona)
                        .get(0))
                .intValue();
    }

    @Test
    @DisplayName("rls: correcto: la persona declara lo suyo con svc_cumplimiento y queda registrado")
    void laPropiaDeclaracionSigueFuncionando() {
        ContextoSesion persona = contexto();

        comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona));

        assertThat(declaraciones(persona.usuarioId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: limite: un privilegiado (BACKOFFICE) sigue pudiendo declarar por otra persona")
    void unPrivilegiadoNoSeToca() {
        ContextoSesion persona = contexto();

        comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), analista()));

        assertThat(declaraciones(persona.usuarioId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: invalido: un participante que declara por otra persona recibe RecursoAjeno y no deja rastro")
    void unParticipanteNoDeclaraPorOtro() {
        ContextoSesion victima = contexto();
        ContextoSesion intruso = contexto();

        assertThatThrownBy(() -> comoServicio(() -> pepCU.ejecutar(pepNacional(victima.usuarioId()), intruso)))
                .isInstanceOf(RecursoAjeno.class);

        assertThat(declaraciones(victima.usuarioId())).isZero();
        assertThat(declaraciones(intruso.usuarioId())).isZero();
    }

    @Test
    @DisplayName("rls: invalido: un rol de servicio tampoco declara por una persona (no es privilegiado)")
    void unRolDeServicioTampoco() {
        ContextoSesion victima = contexto();
        ContextoSesion servicio = ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_ENTREGAS",
                new Traza(UUID.randomUUID().toString()));

        assertThatThrownBy(() -> comoServicio(() -> pepCU.ejecutar(pepNacional(victima.usuarioId()), servicio)))
                .isInstanceOf(RecursoAjeno.class);
        assertThat(declaraciones(victima.usuarioId())).isZero();
    }
}
