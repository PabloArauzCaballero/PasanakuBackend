package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.TurnoAsignado;
import bo.aportaya.grupos.infraestructura.TurnosAsignadosRepositorio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.L2.M01 · Lo que lee {@code grupos.turnos_asignados} (pacto de {@code entregas}): cada turno con su periodo, su cupo
 * y el titular ACTUAL del cupo con su usuario (B-56). La publicacion del inicio la prueban las de CU-137
 * ({@code CU137DesempateSorteadoTest}) y la del traspaso {@code CU64HeredaElTurnoTest}; desde EJEC11 H9 ya no existe el
 * camino de CU-60 que esta clase probaba. Datos sinteticos.
 */
class TurnosAsignadosRepositorioTest extends BaseDeCU64 {

    private final TurnosAsignadosRepositorio repositorio = new TurnosAsignadosRepositorio();

    @Test
    @DisplayName("Correcto · los turnos del grupo, en orden, con periodo, cupo, titular y su usuario, versión 1")
    void delGrupo() {
        Escenario e = escenarioConTurno();

        List<TurnoAsignado> turnos = comoSistema(d -> repositorio.delGrupo(d, e.grupo()));

        assertThat(turnos).hasSize(3);
        assertThat(turnos).extracting(TurnoAsignado::numero).containsExactly(1, 2, 3);
        assertThat(turnos).extracting(TurnoAsignado::version).containsOnly(1L);
        for (TurnoAsignado t : turnos) {
            var fila = dslFixtura.fetchOne(
                    """
                    SELECT tu.periodo_id, tu.cupo_id, cu.participante_id, pa.usuario_id
                      FROM grupos.turno tu JOIN grupos.cupo cu ON cu.id = tu.cupo_id
                      JOIN grupos.participante pa ON pa.id = cu.participante_id
                     WHERE tu.id = ?
                    """,
                    t.turnoId());
            assertThat(t.periodoId()).isEqualTo(fila.get(0));
            assertThat(t.cupoId()).isEqualTo(fila.get(1));
            assertThat(t.titularParticipanteId()).isEqualTo(fila.get(2));
            assertThat(t.titularUsuarioId()).isEqualTo(fila.get(3));
        }
    }

    @Test
    @DisplayName("Límite · un grupo sin turnos (antes del inicio) no tiene nada que publicar, ni por grupo ni por cupo")
    void sinTurnos() {
        UUID grupo = fixtura.grupoConformado(3);
        fixtura.participantesConCupo(grupo, 3);
        fixtura.periodos(grupo, 3, new BigDecimal("1500.00"));

        assertThat(BaseDeCU64.<List<TurnoAsignado>>comoSistema(d -> repositorio.delGrupo(d, grupo)))
                .isEmpty();
        assertThat(BaseDeCU64.<List<TurnoAsignado>>comoSistema(
                        d -> repositorio.delCupo(d, cuposDe(grupo).get(0))))
                .isEmpty();
    }

    @Test
    @DisplayName("Inválido · un turno cuyo cupo no tiene titular no se publica a medias: falla cerrado")
    void turnoSinTitular() {
        Escenario e = escenarioConTurno();
        dslFixtura.execute("UPDATE grupos.cupo SET participante_id = NULL WHERE id = ?", e.cupo());

        assertThatThrownBy(() -> comoSistema(d -> repositorio.delGrupo(d, e.grupo())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no tiene titular");
        assertThatThrownBy(() -> comoSistema(d -> repositorio.delCupo(d, e.cupo())))
                .isInstanceOf(IllegalStateException.class);
    }
}
