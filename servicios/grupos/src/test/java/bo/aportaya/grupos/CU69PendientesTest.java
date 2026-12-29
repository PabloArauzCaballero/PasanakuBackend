package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.InvitacionVigente;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-69 · lo que quien administra puede anular, contra PostgreSQL real. Datos SINTETICOS. */
class CU69PendientesTest extends BaseDeCU69 {

    private List<InvitacionVigente> pendientes(UUID grupo, UUID quien, int limite) {
        return transaccion.execute(t -> invitar.pendientes(grupo, limite, contexto(quien)));
    }

    @Test
    @DisplayName("Dado quien administra un grupo con invitaciones enviadas y sin vencer"
            + " · Cuando pide la lista de las que puede anular"
            + " · Entonces ve solo las suyas vivas, con tope, y la que anula deja de figurar")
    void soloLasVivas() {
        UUID grupo = grupoConCupoLibre();
        UUID administra = participanteActivo(grupo);
        UUID otroGrupo = grupoConCupoLibre();
        UUID deOtroGrupo = participanteActivo(otroGrupo);
        assertThat(pendientes(grupo, administra, 50)).isEmpty();

        UUID primera = invitar(grupo, administra, "+59176000101", false).invitacionId();
        UUID segunda = invitar(grupo, administra, "+59176000102", false).invitacionId();
        invitar(otroGrupo, deOtroGrupo, "+59176000103", false);

        assertThat(pendientes(grupo, administra, 50))
                .extracting(InvitacionVigente::id)
                .containsExactlyInAnyOrder(primera, segunda);
        assertThat(pendientes(grupo, administra, 1)).hasSize(1);

        transaccion.executeWithoutResult(t -> invitar.revocar(primera, contexto(administra)));
        assertThat(pendientes(grupo, administra, 50))
                .extracting(InvitacionVigente::id)
                .containsExactly(segunda);
    }

    @Test
    @DisplayName("rechaza · quien no administra ese grupo no ve ninguna (AP-CU69-07)")
    void ajeno() {
        UUID grupo = grupoConCupoLibre();
        UUID administra = participanteActivo(grupo);
        invitar(grupo, administra, "+59176000104", false);
        UUID deOtroGrupo = participanteActivo(grupoConCupoLibre());

        assertThatThrownBy(() -> pendientes(grupo, deOtroGrupo, 50))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU69-07"));
    }

    @Test
    @DisplayName("rechaza · quien administra el mismo grupo no ve las invitaciones que mando el otro")
    void cadaUnoLasSuyas() {
        UUID grupo = grupoConCupoLibre();
        UUID primero = participanteActivo(grupo);
        UUID segundo = (UUID) dslFixtura
                .fetchOne(
                        """
                        UPDATE grupos.participante SET es_organizador = true WHERE id = (SELECT id FROM grupos.participante
                        WHERE grupo_id = ? AND estado = 'ACTIVO' AND usuario_id <> ? LIMIT 1) RETURNING usuario_id""",
                        grupo,
                        primero)
                .get(0);
        UUID delPrimero = invitar(grupo, primero, "+59176000105", false).invitacionId();
        UUID delSegundo = invitar(grupo, segundo, "+59176000106", false).invitacionId();

        assertThat(pendientes(grupo, primero, 50))
                .extracting(InvitacionVigente::id)
                .containsExactly(delPrimero);
        assertThat(pendientes(grupo, segundo, 50))
                .extracting(InvitacionVigente::id)
                .containsExactly(delSegundo);
    }
}
