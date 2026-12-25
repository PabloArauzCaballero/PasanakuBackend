package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.inversiones.aplicacion.VistaRescate;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que se le devuelve a una persona sale de SU capital (R-BIL-39). Si gano, la ganancia espera a que el aliado la entregue:
 * no se toma de otra persona ni del capital que ella misma dejo invertido. PostgreSQL real; libro y aliado dobles. Que el
 * libro de verdad lo rechace se prueba en nucleo-financiero (CU12RescateDeOtroTest).
 */
class CU125CapitalPropioTest extends BaseDeLiquidacion {

    @Test
    @DisplayName(
            "Dado un rescate parcial con ganancia y otro despues · Cuando se liquidan · Entonces cada uno devuelve su parte del capital, suman lo invertido y las dos ganancias quedan pendientes")
    void dosParcialesConGanancia() {
        conSaldo("5000.00");
        UUID posicion = fondo("1000.00", "100.000000");
        aliado.rescateFondoInmediato(true).valorCuotaAplicado("110.000000");

        VistaRescate primero = cu124.solicitar(pedir(posicion, "4.000000"), ctx);
        assertThat(libro.total(cuenta)).isEqualByComparingTo("4400.00");
        VistaRescate segundo = cu124.solicitar(pedir(posicion, null), ctx);

        assertThat(libro.total(cuenta))
                .as("volvio exactamente lo que habia puesto")
                .isEqualByComparingTo("5000.00");
        // A mano, exito 10 %: 4 x 10 = 40 - 4 = 36, y la marca sube a 109 ; 6 x 10 = 60 - 6 x (110 - 109) x 10 % =
        // 59,40.
        assertThat(rendimientoPendiente(primero.rescateId())).isEqualByComparingTo("36.00");
        assertThat(rendimientoPendiente(segundo.rescateId())).isEqualByComparingTo("59.40");
        assertThat(segundo.mensaje()).contains("Bs 600.00 de tu capital").contains("Bs 59.40 de rendimiento");
    }

    @Test
    @DisplayName(
            "Dado un rescate con perdida · Cuando se liquida · Entonces se acredita lo que quedo, sin rendimiento pendiente, y el rescate cierra")
    void conPerdida() {
        conSaldo("5000.00");
        UUID posicion = fondo("1000.00", "100.000000");
        aliado.rescateFondoInmediato(true).valorCuotaAplicado("98.500000");

        VistaRescate r = cu124.solicitar(pedir(posicion, null), ctx);

        assertThat(r.estado()).isEqualTo("LIQUIDADO");
        assertThat(libro.total(cuenta)).isEqualByComparingTo("4985.00");
        assertThat(contar(
                        "select count(*)::int from inversiones.instruccion_libro where tipo = 'RENDIR' and origen_id = ?",
                        r.rescateId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "reintento: el trabajo programado no toca los rendimientos sin entregar ni los cuenta como atascados, pero el medidor los muestra")
    void elRelojNoLosReintenta() {
        conSaldo("5000.00");
        UUID posicion = fondo("1000.00", "100.000000");
        aliado.rescateFondoInmediato(true).valorCuotaAplicado("110.000000");
        int antes = tx.en(() -> datos.conContexto(sistema(), instrucciones::contarRendimientosSinRecibir));
        VistaRescate r = cu124.solicitar(pedir(posicion, null), ctx);

        aplicador.reintentarPendientes(1000, sistema());
        cu125.sincronizar(r.rescateId(), ctx);

        assertThat(libro.total(cuenta)).isEqualByComparingTo("5000.00");
        assertThat(rendimientoPendiente(r.rescateId())).isEqualByComparingTo("90.00");
        assertThat(tx.<Integer>en(() -> datos.conContexto(sistema(), instrucciones::contarRendimientosSinRecibir)))
                .isEqualTo(antes + 1);
        List<InstruccionRepositorio.Instruccion> aReintentar =
                tx.en(() -> datos.conContexto(sistema(), d -> instrucciones.pendientes(d, 1000)));
        assertThat(aReintentar).noneMatch(i -> "RENDIR".equals(i.tipo()));
    }
}
