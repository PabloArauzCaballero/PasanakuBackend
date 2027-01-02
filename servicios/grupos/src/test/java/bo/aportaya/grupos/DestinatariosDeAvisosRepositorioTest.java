package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.ConsultarDestinatariosDeAvisos;
import bo.aportaya.grupos.dominio.DestinatariosDeAvisos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** D-16 · a quien avisar, sobre PostgreSQL real y con el rol {@code svc_grupos}. Datos sinteticos. */
class DestinatariosDeAvisosRepositorioTest extends BaseDeCU60 {

    private Optional<DestinatariosDeAvisos> preguntar(UUID grupo) {
        var consulta = new ConsultarDestinatariosDeAvisos(new Datos(dsl), "America/La_Paz");
        // Quien pregunta es la cuenta de servicio: no integra el grupo.
        var servicio = ContextoSesion.de(
                UUID.randomUUID(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(s -> consulta.de(grupo, servicio));
    }

    @Test
    @DisplayName("correcto · antes del sorteo: cada integrante con su usuario, sin turno")
    void sinTurnos() {
        UUID grupo = fixtura.grupoConformado(3);
        var participantes = fixtura.participantesConCupo(grupo, 3);

        var salida = preguntar(grupo).orElseThrow();

        assertThat(salida.nombre()).isEqualTo("Grupo de prueba");
        assertThat(salida.cuposTotales()).isEqualTo(3);
        assertThat(salida.fechaSorteo()).isNull();
        assertThat(salida.integrantes())
                .extracting(DestinatariosDeAvisos.Integrante::participanteId)
                .containsExactlyInAnyOrderElementsOf(participantes);
        assertThat(salida.integrantes()).allSatisfy(i -> {
            assertThat(i.usuarioId()).isNotNull();
            assertThat(i.turno()).isNull();
            assertThat(i.fechaTurno()).isNull();
        });
    }

    @Test
    @DisplayName("limite · con turnos: uno por integrante, con su fecha; quien salio del grupo no figura")
    void conTurnosYUnRetirado() {
        UUID grupo = fixtura.grupoConformado(3);
        var participantes = fixtura.participantesConCupo(grupo, 3);
        var cupos = participantes.stream()
                .map(p -> dslFixtura
                        .fetchOne("SELECT id FROM grupos.cupo WHERE participante_id = ?", p)
                        .get(0, UUID.class))
                .toList();
        fixtura.turnos(grupo, fixtura.periodos(grupo, 3, new BigDecimal("1500.00")), cupos);
        dslFixtura.execute("UPDATE grupos.participante SET estado = 'RETIRADO' WHERE id = ?", participantes.get(2));

        var integrantes = preguntar(grupo).orElseThrow().integrantes();

        assertThat(integrantes).hasSize(2).allSatisfy(i -> {
            assertThat(i.turno()).isBetween(1, 2);
            assertThat(i.fechaTurno()).isNotNull();
        });
    }

    @Test
    @DisplayName("limite · un grupo cancelado lo dice; uno conformado no")
    void cancelado() {
        UUID grupo = fixtura.grupoConformado(3);
        assertThat(preguntar(grupo).orElseThrow().cancelado()).isFalse();
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'CANCELADO' WHERE id = ?", grupo);

        assertThat(preguntar(grupo).orElseThrow().cancelado()).isTrue();
    }

    @Test
    @DisplayName("invalido · un grupo que no existe da vacio")
    void inexistente() {
        assertThat(preguntar(UUID.randomUUID())).isEmpty();
    }
}
