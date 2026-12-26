package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Recurso AJENO en CU-69 (matriz negativa, H2.S1.M4) contra PostgreSQL real: quien no es participante habilitado de un
 * grupo no invita a el —AP-CU69-07— y no deja invitacion ni consume cupo. Datos SINTETICOS.
 */
class CU69InvitarAjenoTest extends BaseDeCU69 {

    @Test
    @DisplayName("rechaza a quien no es del grupo: ni comprueba el emisor ni invita (AP-CU69-07) y no deja invitacion")
    void emisorAjenoNoInvita() {
        UUID grupo = grupoConCupoLibre();
        UUID miembro = participanteActivo(grupo);
        UUID otroGrupo = grupoConCupoLibre();
        UUID ajeno = participanteActivo(otroGrupo);
        int antes = invitacionesDe(grupo);

        assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> invitar.comprobarEmisor(grupo, contexto(ajeno))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU69-07"));
        assertThatThrownBy(() -> invitar(grupo, ajeno, "+59176000099", false, false))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU69-07"));

        assertThat(invitacionesDe(grupo)).as("la invitacion ajena no existe").isEqualTo(antes);
        // Limite: quien SI es del grupo invita (la negativa no es un 422 para todos).
        assertThat(invitar(grupo, miembro, "+59176000098", false, false).invitacionId())
                .isPresent();
    }

    @Test
    @DisplayName("rechaza a un integrante que no administra el grupo: no invita ni pasa la comprobacion para revocar")
    void integranteQueNoAdministraNoInvita() {
        UUID grupo = grupoConCupoLibre();
        UUID administra = participanteActivo(grupo);
        UUID integrante = (UUID) dslFixtura
                .fetchOne(
                        "SELECT usuario_id FROM grupos.participante WHERE grupo_id = ? AND estado = 'ACTIVO' AND NOT es_organizador LIMIT 1",
                        grupo)
                .get(0);
        int antes = invitacionesDe(grupo);

        for (org.assertj.core.api.ThrowableAssert.ThrowingCallable intento :
                java.util.List.<org.assertj.core.api.ThrowableAssert.ThrowingCallable>of(
                        () -> transaccion.executeWithoutResult(
                                t -> invitar.comprobarEmisor(grupo, contexto(integrante))),
                        () -> transaccion.executeWithoutResult(
                                t -> invitar.comprobarAdministrador(grupo, contexto(integrante))),
                        () -> invitar(grupo, integrante, "+59176000097", false, false))) {
            assertThatThrownBy(intento).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                            e.codigo().valor())
                    .isEqualTo("AP-CU69-07"));
        }

        assertThat(invitacionesDe(grupo)).isEqualTo(antes);
        transaccion.executeWithoutResult(t -> invitar.comprobarAdministrador(grupo, contexto(administra)));
    }
}
