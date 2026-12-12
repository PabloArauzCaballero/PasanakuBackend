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
}
