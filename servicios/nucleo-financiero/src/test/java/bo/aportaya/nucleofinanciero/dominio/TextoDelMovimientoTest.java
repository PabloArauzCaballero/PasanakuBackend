package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que la persona lee en sus movimientos. */
class TextoDelMovimientoTest {

    private static final String ID = "7e3fd0bc-8623-4c96-bab4-a4a9610ec4bd";

    @Test
    @DisplayName("correcto · los textos que el libro guarda con un identificador se leen sin el")
    void sinIdentificador() {
        Map.of(
                        "Recargo por mora cobrado a quien espero, pago " + ID,
                                "Recargo por mora cobrado a quien espero",
                        "Entrega del pozo " + ID, "Entrega del pozo",
                        "Cobertura del fondo " + ID, "Cobertura del fondo",
                        "Reembolso " + ID + " del pago " + ID, "Reembolso",
                        "Reverso de: Entrega del pozo " + ID, "Reverso de: Entrega del pozo",
                        "Retiro de saldo, orden " + ID, "Retiro de saldo",
                        "Devolucion de comision " + ID + " (evento " + ID + ")", "Devolucion de comision")
                .forEach((guardado, leido) ->
                        assertThat(TextoDelMovimiento.legible(guardado)).isEqualTo(leido));
    }

    @Test
    @DisplayName(
            "limite · sin identificador no cambia nada, ni una palabra «pago»; solo un identificador no queda vacio")
    void bordes() {
        for (String igual :
                new String[] {"Pago en un negocio", "Almuerzo, pago de Ana", "Recarga acreditada", "1234-5678"}) {
            assertThat(TextoDelMovimiento.legible(igual)).isEqualTo(igual);
        }
        assertThat(TextoDelMovimiento.legible(ID)).isEqualTo("Movimiento");
        assertThat(TextoDelMovimiento.legible(null)).isNull();
    }
}
