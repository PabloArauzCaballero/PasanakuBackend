package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-69 · Reglamento al achicar (decision del dueño 2026-10-30): cada integrante ACTIVO acepta la version nueva por la
 * firma del reglamento, una sola vez, y el sorteo espera a que la acepten todos. Partida de
 * {@link CU69ReglamentoAlIniciarTest} (limite de 300 lineas). Sobre PostgreSQL real con el rol de base del servicio
 * ({@code SET LOCAL ROLE svc_grupos}); datos sinteticos.
 */
class CU69AceptacionDelReglamentoTest extends BaseDeReglamentoAlIniciar {

    @Test
    @DisplayName("Dado un grupo recien iniciado con la version 2 del reglamento vigente · "
            + "Cuando un integrante la acepta dos veces · "
            + "Entonces queda UNA aceptacion, el cupo no cambia y el detalle ya no se la pide")
    void aceptarDosVecesEsIdempotente() {
        UUID grupo = grupoConVersion1();
        iniciarConElRolDelServicio(grupo, UUID.randomUUID());
        UUID juan = usuarioDelCupo(grupo, 2);
        String hash = hashVigente(grupo);
        var cupoAntes = dsl.fetchOne(
                        "SELECT id, estado, numero FROM grupos.cupo WHERE grupo_id = ? AND numero = 2", grupo)
                .intoMap();

        var primera = aceptarConElRolDelServicio(grupo, hash, juan);
        var segunda = aceptarConElRolDelServicio(grupo, hash, juan);

        assertThat(segunda.participanteId()).isEqualTo(primera.participanteId());
        assertThat(primera.grupoConformado()).isFalse();
        assertThat(primera.estadoDelGrupo()).isEqualTo("CONFORMADO");
        assertThat(contar(
                        """
                        SELECT count(*) FROM grupos.aceptacion_reglamento a
                          JOIN grupos.reglamento_grupo r ON r.id = a.reglamento_id
                         WHERE r.grupo_id = ? AND r.version = 2 AND a.participante_id = ?
                        """,
                        grupo,
                        primera.participanteId()))
                .isEqualTo(1);
        assertThat(dsl.fetchOne("SELECT id, estado, numero FROM grupos.cupo WHERE grupo_id = ? AND numero = 2", grupo)
                        .intoMap())
                .isEqualTo(cupoAntes);
        assertThat(detalleDe(grupo, juan).reglamentoPendienteDeAceptar()).isFalse();
    }

    @Test
    @DisplayName("Dado un grupo recien iniciado con la version 2 del reglamento vigente · "
            + "Cuando un integrante acepta con el hash de la version 1 · "
            + "Entonces recibe AP-CU69-05 y no queda ninguna aceptacion de la version 2")
    void hashQueNoEsElVigente() {
        UUID grupo = grupoConVersion1();
        iniciarConElRolDelServicio(grupo, UUID.randomUUID());
        UUID juan = usuarioDelCupo(grupo, 2);

        assertThatThrownBy(() -> aceptarConElRolDelServicio(grupo, sha256(TEXTO_V1), juan))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU69-05"));
        assertThat(aceptacionesDeLaVersion(grupo, 2)).isZero();
    }

    @Test
    @DisplayName("Dado un grupo recien iniciado con 8 integrantes y la version 2 del reglamento vigente · "
            + "Cuando la aceptan 7 y despues el octavo · "
            + "Entonces con 7 el detalle todavia se la pide al octavo, con los 8 a nadie, y nadie puede sortear")
    void conTodosAceptadosNadieLaDebe() {
        UUID grupo = grupoConVersion1();
        iniciarConElRolDelServicio(grupo, UUID.randomUUID());
        String hash = hashVigente(grupo);

        for (int numero = 1; numero <= 7; numero++) {
            aceptarConElRolDelServicio(grupo, hash, usuarioDelCupo(grupo, numero));
        }
        assertThat(detalleDe(grupo, usuarioDelCupo(grupo, 8)).reglamentoPendienteDeAceptar())
                .as("falta uno")
                .isTrue();
        aceptarConElRolDelServicio(grupo, hash, usuarioDelCupo(grupo, 8));

        assertThat(aceptacionesDeLaVersion(grupo, 2)).isEqualTo(8);
        assertThat(detalleDe(grupo, usuarioDelCupo(grupo, 8)).reglamentoPendienteDeAceptar())
                .isFalse();
        // ADR-059: el sorteo se retiro; el orden ya lo fijo el inicio.
        assertThat(detalleDe(grupo, organizador).puedeSortear()).isFalse();
    }

    @Test
    @DisplayName("Dado un grupo recien iniciado donde todos tienen la version 1 y solo 7 de 8 aceptaron la version 2 · "
            + "Cuando el organizador compromete el sorteo · "
            + "Entonces el servidor responde AP-CU60-05 y no agrega ningun sorteo · "
            + "Y con los 8 aceptados responde AP-CU60-02 porque el inicio ya dejo el sorteo de desempate")
    void elServidorExigeLaVersionVigenteParaSortear() {
        UUID grupo = grupoConVersion1();
        iniciarConElRolDelServicio(grupo, UUID.randomUUID());
        String hash = hashVigente(grupo);
        for (int numero = 1; numero <= 7; numero++) {
            aceptarConElRolDelServicio(grupo, hash, usuarioDelCupo(grupo, numero));
        }
        // P-19: el inicio ya dejo UN sorteo (el de desempate, REVELADO); lo que se mide es lo que agrega CU-60.
        String comprometidos =
                "SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ? AND estado = 'COMPROMETIDO'";
        assertThat(contar("SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo))
                .isEqualTo(1);

        assertThatThrownBy(() -> comprometerConElRolDelServicio(grupo))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU60-05"));
        assertThat(contar("SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
        assertThat(contar(comprometidos, grupo)).isZero();

        // Con la firma vigente completa, CU-60 ya no puede reemplazar el sorteo que fijo el orden (uq_sorteo_grupo).
        String hashDelInicio = dsl.fetchOne(
                        "SELECT hash_semilla_previo FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo)
                .get(0, String.class);
        aceptarConElRolDelServicio(grupo, hash, usuarioDelCupo(grupo, 8));
        assertThatThrownBy(() -> comprometerConElRolDelServicio(grupo))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU60-02"));
        assertThat(contar("SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
        assertThat(contar(comprometidos, grupo)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ? AND hash_semilla_previo = ?",
                        grupo,
                        hashDelInicio))
                .isEqualTo(1);
    }
}
