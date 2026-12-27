package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-65 y CU-215 · ALR-72 cuenta lo mismo que frena a {@code grupos}. La funcion y la regla viven aparte: aca se comparan. */
class CU65AlarmaDeTurnoSinDuenoTest extends BaseDeTurnoDevuelto {

    @Test
    @DisplayName(
            "Dado un pago devuelto que no se sabe de quién es · Cuando corre la alarma · Entonces cuenta el grupo con la misma regla que lo frena, y desde cuándo, sin decir cuál ni quién")
    void cuentaLoMismoQueFrena() {
        int antes = sinSaber();
        assertThat(alarma()).isEqualTo(antes);
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        retirar(ultimo, "0.00", "0.00", "NEUTRA", false);
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusHours(3));
        assertThat(alarma()).as("cobrado: nada que aclarar").isEqualTo(antes);
        devolver(grupo, ultimo);
        frena(antes + 1);
        assertThat(uno(
                        "SELECT (f.desde <= t.devuelto_en)::text FROM aportes.fn_ops_devueltas_sin_saber_de_quien() f, grupos.turno t WHERE t.id = ?",
                        ultimo.id()))
                .isEqualTo("true");

        // Si el cupo pasa a otra persona, el turno tiene dueño segun como este ella en el grupo: los mismos estados en
        // los dos lados.
        UUID otra = turnos.get(1).participanteId();
        dslFixtura.execute(
                "UPDATE grupos.cupo SET participante_id = ? WHERE id = (SELECT cupo_id FROM grupos.turno WHERE id = ?)",
                otra,
                ultimo.id());
        for (EstadoDeParticipante estado : EstadoDeParticipante.values()) {
            dslFixtura.execute("UPDATE grupos.participante SET estado = ? WHERE id = ?", estado.name(), otra);
            frena(EstadoDeParticipante.VINCULADOS.contains(estado) ? antes : antes + 1);
        }

        for (String dato : List.of("true", "false")) {
            dslFixtura.execute(
                    "UPDATE grupos.solicitud_retiro SET ya_habia_cobrado = ?::boolean WHERE participante_id = ?",
                    dato,
                    ultimo.participanteId());
            frena(antes);
        }
    }

    @Test
    @DisplayName("rls: solo el rol de las alarmas la ejecuta, y ese rol no lee los turnos ni los retiros")
    void soloLaAlarma() {
        assertThat(
                        dslFixtura.fetchValue(
                                """
                        SELECT string_agg(rolname, ',') FROM pg_roles
                         WHERE NOT rolsuper AND rolname !~ '^pg_'
                           AND has_function_privilege(oid, 'aportes.fn_ops_devueltas_sin_saber_de_quien()', 'EXECUTE')
                        """))
                .isEqualTo("rol_alarmas");
        assertThat(
                        dslFixtura.fetchValue(
                                """
                        SELECT has_table_privilege('rol_alarmas', 'grupos.turno', 'SELECT')
                            OR has_table_privilege('rol_alarmas', 'grupos.solicitud_retiro', 'SELECT')
                        """))
                .isEqualTo(false);
    }

    private void frena(int cuantos) {
        assertThat(sinSaber()).as("grupos").isEqualTo(cuantos);
        assertThat(alarma()).as("ALR-72").isEqualTo(cuantos);
    }

    private static int alarma() {
        return dslFixtura
                .fetchOne("SELECT cuantos FROM aportes.fn_ops_devueltas_sin_saber_de_quien()")
                .get(0, Integer.class);
    }
}
