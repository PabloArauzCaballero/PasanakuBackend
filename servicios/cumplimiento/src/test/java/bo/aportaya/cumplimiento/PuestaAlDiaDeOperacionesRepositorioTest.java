package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.LibroNoDisponible;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ninguna operacion del libro queda sin evaluar, aunque su aviso no haya llegado nunca. */
class PuestaAlDiaDeOperacionesRepositorioTest extends EscenarioDeUmbrales {

    @Test
    @DisplayName("correcto: recupera en varias paginas las operaciones sin aviso, y la segunda corrida no cambia nada")
    void recuperaLoPerdido() {
        avisar(confirmar("RECARGA", "100.00", 0));
        confirmar("RECARGA", "200.00", 0);
        confirmar("RECARGA", "300.00", 1);
        UUID cruce = confirmar("RECARGA", "400.00", 1);
        confirmar("RECARGA", "50.00", 2);

        var primera = puestaAlDia().ejecutar();
        assertThat(primera.cotejadas()).isEqualTo(5);
        assertThat(primera.recuperadas()).isEqualTo(4);
        assertThat(registradas("PCC-01")).containsExactly(cruce);

        var segunda = puestaAlDia().ejecutar();
        assertThat(segunda.cotejadas()).as("el cursor avanzo").isZero();
        assertThat(registradas("PCC-01")).containsExactly(cruce);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("limite: lo que llega por aviso no mueve el cursor, asi que un hueco anterior se recupera igual")
    void huecoAnterior() {
        UUID perdida = confirmar("RECARGA", "900.00", 0);
        UUID avisada = confirmar("RECARGA", "200.00", 1);
        UUID fueraDeVentana = confirmar("RECARGA", "50.00", -40);
        avisar(avisada);
        // La que entra en la ventana de la avisada se midio con ella; la que no, espera a la puesta al dia.
        assertThat(estado(perdida)).isEqualTo("EVALUADA");
        assertThat(estado(fueraDeVentana)).isEqualTo("NO_LLEGO");
        puestaAlDia().ejecutar();
        assertThat(estado(fueraDeVentana)).isEqualTo("EVALUADA");
        assertThat(registradas("PCC-01")).containsExactly(avisada);
    }

    @Test
    @DisplayName("invalido: una operacion que falla no frena a las demas y se vuelve a intentar")
    void unaFalla() {
        UUID mala = confirmar("RECARGA", "900.00", 0);
        UUID buena = confirmar("RECARGA", "200.00", 0);
        var original = libro.operaciones.get(mala);
        // Un importe que la base rechaza: el doble incumple a proposito.
        libro.operaciones.put(
                mala,
                new bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion(
                        mala,
                        original.secuencia(),
                        original.tipo(),
                        original.titularId(),
                        java.math.BigDecimal.ZERO,
                        "USD",
                        original.ocurridaEn()));
        assertThat(puestaAlDia().ejecutar().fallidas()).isEqualTo(1);
        assertThat(estado(buena)).isEqualTo("EVALUADA");
        assertThat(estado(mala)).isEqualTo("NO_LLEGO");

        libro.operaciones.put(mala, original);
        assertThat(puestaAlDia().ejecutar().fallidas()).isZero();
        assertThat(registradas("PCC-01")).containsExactly(buena);
    }

    @Test
    @DisplayName("limite: una pendiente que el cursor ya paso se resuelve sola cuando aparece la cotizacion")
    void pendienteAnteriorAlCursor() {
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        assertThat(puestaAlDia().ejecutar().resueltas()).isZero();
        assertThat(estado(carga)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        EvaluacionDeOperacionesRepositorioTest.cotizacion("2026-11-01", "0.143678");
        assertThat(puestaAlDia().ejecutar().resueltas()).isEqualTo(1);
        assertThat(registradas("PCC-01")).containsExactly(carga);
    }

    @Test
    @DisplayName("caida del dependido: con el libro caido no avanza, y al volver recupera todo")
    void libroCaido() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        libro.caido = true;
        assertThatThrownBy(() -> puestaAlDia().ejecutar()).isInstanceOf(LibroNoDisponible.class);
        libro.caido = false;
        puestaAlDia().ejecutar();
        assertThat(registradas("PCC-01")).containsExactly(carga);
    }

    @Test
    @DisplayName("control: si falta un registro, la comparacion independiente lo cuenta")
    void controlDetectaFaltante() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        avisar(carga);
        assertThat(faltantes()).isZero();
        // El registro es append-only; para provocar la falta se evalua otra operacion sin pasar por el motor.
        UUID otra = confirmar("RECARGA", "1200.00", 5);
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.operacion_evaluada_uif
                    (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                     tipo_cambio_aplicado, monto_equivalente_usd, fecha_operacion, ocurrida_en, estado, evaluada_en)
                VALUES (?, ?, ?, 'RECARGA', 'CARGA_BILLETERA', 1200, 'USD', 1, 1200, ?::date, ?::timestamptz,
                        'EVALUADA', now())
                """,
                otra,
                libro.operaciones.get(otra).secuencia(),
                usuario,
                DIA.plusDays(5),
                mediodia(5));
        assertThat(faltantes()).isEqualTo(1);
    }
}
