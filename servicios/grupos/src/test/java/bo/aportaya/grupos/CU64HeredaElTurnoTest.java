package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Record;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-17.2 (Pablo, 2026-12-02, vinculante) · Quien recibe un cupo por traspaso (CU-64) HEREDA el turno del cupo: mismo
 * número y periodo, y {@code grupos.turnos_asignados} lo republica con el titular nuevo y una versión mayor, para que
 * {@code entregas} le pague al entrante. Datos sintéticos.
 */
class CU64HeredaElTurnoTest extends BaseDeCU64 {

    private static final String TIPO = "grupos.turnos_asignados";

    private List<Record> turnosPublicados(UUID grupo) {
        return dslFixtura.fetch(
                """
                SELECT (t ->> 'turnoId')::uuid AS turno, (t ->> 'numero')::int AS numero,
                       (t ->> 'periodoId')::uuid AS periodo, (t ->> 'cupoId')::uuid AS cupo,
                       (t ->> 'titularParticipanteId')::uuid AS titular,
                       (t ->> 'titularUsuarioId')::uuid AS usuario, (t ->> 'version')::int AS version
                  FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'turnos') t
                 WHERE e.agregado_id = ? AND e.tipo = ?
                 ORDER BY (t ->> 'version')::int
                """,
                grupo,
                TIPO);
    }

    private UUID usuarioDe(UUID participante) {
        return (UUID) dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0);
    }

    private Record turnoDelCupo(UUID cupo) {
        return dslFixtura.fetchOne("SELECT id, orden_asignado, periodo_id FROM grupos.turno WHERE cupo_id = ?", cupo);
    }

    private UUID traspasarA(Escenario e, UUID entrante, Optional<UUID> acuerdo) {
        return transaccion.execute(x -> traspasar.ejecutar(
                new bo.aportaya.grupos.aplicacion.CU64TraspasarCupo.EntradaTraspaso(
                        e.cupo(),
                        entrante,
                        "RETIRO",
                        true,
                        "COMPLETO",
                        kycMinimoDe(e.grupo()),
                        100,
                        0,
                        true,
                        true,
                        acuerdo),
                contexto()));
    }

    private UUID acuerdoAprobado(UUID grupo, UUID cupo, UUID entrante) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.acuerdo
                    (id, grupo_id, tipo, descripcion, propuesto_por, quorum_requerido, votos_a_favor,
                     votos_en_contra, abstenciones, estado, referencia_afectada_id, entrante_participante_id,
                     abierto_en, cierra_en)
                VALUES (?, ?, 'ADMISION_REEMPLAZO', 'traspaso de prueba', ?, 0.600, 3, 0, 0, 'APROBADO', ?, ?,
                        now() - interval '2 days', now() - interval '1 day')
                """,
                id,
                grupo,
                fixtura.usuario(),
                cupo,
                entrante);
        return id;
    }

    @Test
    @DisplayName("Dado un grupo iniciado y un cupo con turno · Cuando su titular lo traspasa · "
            + "Entonces el entrante hereda el turno con el mismo número y periodo · "
            + "Y turnos_asignados lo republica con el usuario del entrante y versión 2")
    void heredaElTurno() {
        Escenario e = escenarioConTurno();
        Record antes = turnoDelCupo(e.cupo());

        traspasarA(e, e.entrante(), Optional.empty());

        Record despues = turnoDelCupo(e.cupo());
        assertThat(despues.get("id")).isEqualTo(antes.get("id"));
        assertThat(despues.get("orden_asignado")).isEqualTo(antes.get("orden_asignado"));
        assertThat(despues.get("periodo_id")).isEqualTo(antes.get("periodo_id"));
        List<Record> publicados = turnosPublicados(e.grupo());
        assertThat(publicados).hasSize(1);
        Record t = publicados.get(0);
        assertThat(t.get("turno")).isEqualTo(antes.get("id"));
        assertThat(((Number) t.get("numero")).intValue()).isEqualTo(((Number) antes.get("orden_asignado")).intValue());
        assertThat(t.get("periodo")).isEqualTo(antes.get("periodo_id"));
        assertThat(t.get("cupo")).isEqualTo(e.cupo());
        assertThat(t.get("titular")).isEqualTo(e.entrante());
        assertThat(t.get("usuario")).isEqualTo(usuarioDe(e.entrante()));
        assertThat(t.get("usuario")).isNotEqualTo(usuarioDe(e.saliente()));
        assertThat(((Number) t.get("version")).intValue()).isEqualTo(2);
    }

    @Test
    @DisplayName("Dado un cupo traspasado dos veces · Cuando se publica cada traspaso · "
            + "Entonces las versiones son 2 y 3 y la última lleva al segundo entrante")
    void dosTraspasos() {
        Escenario e = escenarioConTurno();
        UUID segundo = fixtura.participanteSuelto(e.grupo());

        traspasarA(e, e.entrante(), Optional.empty());
        traspasarA(new Escenario(e.grupo(), e.cupo(), e.entrante(), segundo), segundo, Optional.empty());

        List<Record> publicados = turnosPublicados(e.grupo());
        assertThat(publicados)
                .extracting(r -> ((Number) r.get("version")).intValue())
                .containsExactly(2, 3);
        assertThat(publicados.get(1).get("titular")).isEqualTo(segundo);
        assertThat(publicados.get(1).get("usuario")).isEqualTo(usuarioDe(segundo));
    }

    @Test
    @DisplayName("Dado un grupo todavía sin iniciar · Cuando se traspasa un cupo · "
            + "Entonces cambia el titular y no se publica ningún turno")
    void antesDelInicio() {
        UUID grupo = fixtura.grupoConformado(3);
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        fixtura.periodos(grupo, 3, new BigDecimal("1500.00"));
        UUID cupo = cuposDe(grupo).get(0);
        UUID entrante = fixtura.participanteSuelto(grupo);
        Escenario e = new Escenario(grupo, cupo, participantes.get(0), entrante);

        traspasarA(e, entrante, Optional.empty());

        assertThat(titularDelCupo(cupo)).isEqualTo(entrante);
        assertThat(turnosPublicados(grupo)).isEmpty();
    }

    @Test
    @DisplayName("reintento: el mismo acuerdo dos veces devuelve el traspaso original y no republica el turno")
    void reintentoNoRepublica() {
        Escenario e = escenarioConTurno();
        UUID acuerdo = acuerdoAprobado(e.grupo(), e.cupo(), e.entrante());

        UUID primero = traspasarA(e, e.entrante(), Optional.of(acuerdo));
        UUID segundo = traspasarA(e, e.entrante(), Optional.of(acuerdo));

        assertThat(segundo).isEqualTo(primero);
        assertThat(turnosPublicados(e.grupo())).hasSize(1);
    }

    @Test
    @DisplayName("rechaza el traspaso del saliente en mora: no mueve el cupo ni publica el turno")
    void rechazadoNoPublica() {
        Escenario e = escenarioConTurno();

        assertThatThrownBy(() -> traspasar(e, false, "COMPLETO", 0)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(titularDelCupo(e.cupo())).isEqualTo(e.saliente());
        assertThat(turnosPublicados(e.grupo())).isEmpty();
    }
}
