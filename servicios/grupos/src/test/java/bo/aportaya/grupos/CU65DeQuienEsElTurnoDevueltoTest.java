package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-65 y CU-215 · el banco devuelve el pago de alguien que se retiro. De quien es esa bolsa lo dice si ya habia cobrado al irse, no
 * como le quedo la cuenta. {@code entregas} es un doble de contrato (sus dos avisos); la base y el rol, reales.
 */
class CU65DeQuienEsElTurnoDevueltoTest extends BaseDeTurnoDevuelto {

    /** {@code guardado} falso: un retiro de antes de guardar el dato. {@code posicion}: como quedo esa fila. */
    @ParameterizedTest(name = "aportó {0}, debe {1}, {2}, dato guardado {3}")
    @CsvSource({
        "0.00, 0.00, NEUTRA, true",
        "500.00, 500.00, NEUTRA, true",
        "100.00, 0.00, ACREEDORA, true",
        "100.00, 100.00, DEUDORA, true",
        "0.00, 0.00, NEUTRA, false",
        "500.00, 500.00, NEUTRA, false",
        "100.00, 0.00, ACREEDORA, false",
        "100.00, 100.00, DEUDORA, false",
    })
    @DisplayName(
            "Dado quien se fue sin haber cobrado, le haya quedado algo a favor, nada o una deuda · Cuando el banco devuelve lo que igual se le pagó · Entonces el turno no es suyo, el grupo termina y su plata entra al reparto")
    void seFueSinCobrar(String aportado, String debe, String posicion, boolean guardado) {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        retirar(ultimo, aportado, debe, posicion, guardado);
        cobranTodos(grupo, turnos, OffsetDateTime.now());

        devolver(grupo, ultimo);

        assertThat(titular(ultimo)).isEmpty();
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).containsExactly(entregaDe(ultimo).toString());
        assertThat(yaHabiaCobrado(ultimo)).isEqualTo("false");
    }

    @ParameterizedTest(name = "{0}, dato guardado {1}")
    @CsvSource({"NEUTRA, true", "DEUDORA, true", "NEUTRA, false", "DEUDORA, false"})
    @DisplayName(
            "Dado quien cobró y después se fue, sin deuda o con ella · Cuando el banco devuelve su pago una vez y otra · Entonces el turno sigue siendo suyo y el grupo lo espera")
    void seFueDespuesDeCobrar(String posicion, boolean guardado) {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno primero = turnos.get(0);
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusMinutes(1));
        retirar(primero, "300.00", "0.00", posicion, guardado);

        for (int vez = 0; vez < 2; vez++) {
            devolver(grupo, primero);
            assertThat(titular(primero)).contains(primero.participanteId());
            pasoLaFechaDe(primero);
            assertThat(cerrar()).doesNotContain(grupo);
            assertThat(estado(primero)).isEqualTo("PROGRAMADO");
            if (vez == 0) {
                entregar(grupo, primero, UUID.randomUUID(), OffsetDateTime.now().plusSeconds(20));
                devueltoEn = OffsetDateTime.now().plusSeconds(40);
            }
        }
        assertThat(yaHabiaCobrado(primero)).isEqualTo("true");
        entregar(grupo, primero, UUID.randomUUID(), OffsetDateTime.now().plusSeconds(60));
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado quien cobró y después se fue, sin el dato guardado · Cuando su pago nuevo llega antes que la devolución del anterior · Entonces no se olvida que ya había cobrado, y si vuelve también el nuevo el turno sigue siendo suyo")
    void elPagoNuevoLlegaAntesQueLaDevolucion() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno primero = turnos.get(0);
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusMinutes(1));
        retirar(primero, "300.00", "0.00", "NEUTRA", false);

        entregar(grupo, primero, UUID.randomUUID(), OffsetDateTime.now().plusSeconds(20));
        devolver(grupo, primero);
        assertThat(estado(primero)).as("la vieja no deshace el pago nuevo").isEqualTo("COBRADO");

        devueltoEn = OffsetDateTime.now().plusSeconds(40);
        devolver(grupo, primero);

        assertThat(estado(primero)).isEqualTo("PROGRAMADO");
        assertThat(yaHabiaCobrado(primero)).isEqualTo("true");
        assertThat(titular(primero)).contains(primero.participanteId());
        pasoLaFechaDe(primero);
        assertThat(cerrar()).doesNotContain(grupo);
    }

    @Test
    @DisplayName(
            "Dado un retiro de antes del que no se puede saber si ya había cobrado · Cuando el banco devuelve su pago · Entonces no se paga, no se anula ni se reparte, queda contado y sigue cuando una persona lo aclara")
    void noSeSabe() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        int antes = sinSaber();
        retirar(ultimo, "0.00", "0.00", "NEUTRA", false);
        // Se entrego antes del retiro y se anoto aca despues: los dos hechos no coinciden.
        cobranTodos(grupo, turnos, OffsetDateTime.now().minusHours(3));

        devolver(grupo, ultimo);

        assertThat(yaHabiaCobrado(ultimo)).isEqualTo("null");
        assertThat(titular(ultimo)).isEmpty();
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).doesNotContain(grupo);
        assertThat(estado(ultimo)).isEqualTo("PROGRAMADO");
        assertThat(sinSaber()).isEqualTo(antes + 1);

        dslFixtura.execute(
                "UPDATE grupos.solicitud_retiro SET ya_habia_cobrado = false WHERE participante_id = ?",
                ultimo.participanteId());
        assertThat(cerrar()).contains(grupo);
        avisar(AvisarRepartoDelCierre.NADA);
        assertThat(sinNuevaEntrega(grupo)).hasSize(1);
        assertThat(sinSaber()).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un aviso de cierre que recibió una versión anterior · Cuando se pide volver a mandar los de antes de un momento · Entonces sale uno más con lo mismo, una sola vez, y uno futuro espera")
    void volverAMandar() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        OffsetDateTime antesDeTodo = OffsetDateTime.now();
        retirar(ultimo, "100.00", "0.00", "ACREEDORA", true);
        cobranTodos(grupo, turnos, OffsetDateTime.now());
        devolver(grupo, ultimo);
        pasoLaFechaDe(ultimo);
        assertThat(cerrar()).contains(grupo);
        UUID sinDevuelta = terminadoSinDevuelta();
        avisar(AvisarRepartoDelCierre.NADA);

        avisar(antesDeTodo);
        avisar(OffsetDateTime.now().plusHours(1));
        assertThat(cargas(grupo)).hasSize(1);

        OffsetDateTime desde = OffsetDateTime.now();
        for (int vez = 0; vez < 3; vez++) {
            avisar(desde);
        }
        assertThat(cargas(grupo)).hasSize(2);
        assertThat(cargas(grupo).get(1)).isEqualTo(cargas(grupo).get(0));
        assertThat(cargas(sinDevuelta)).as("solo los que lo necesitan").hasSize(1);
    }
}
