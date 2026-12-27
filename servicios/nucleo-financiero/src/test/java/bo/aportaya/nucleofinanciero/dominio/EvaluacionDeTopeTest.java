package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.EvaluacionDeTope.Tope;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-40 · cuanto se puede todavia, como dato. */
class EvaluacionDeTopeTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static Tope tope(String ventana, String maximo, String consumido) {
        return new Tope("RETIRO", ventana, Optional.of(bob(maximo)), Optional.empty(), bob(consumido), 0);
    }

    private static Optional<Dinero> queda(String monto, Tope... topes) {
        return EvaluacionDeTope.evaluar(List.of(topes), bob(monto)).queda();
    }

    @Test
    @DisplayName("correcto · con varias ventanas queda la menor, aunque la que frena primero sea otra")
    void laMenor() {
        assertThat(queda("900.00", tope("DIA", "1000.00", "200.00"), tope("MES", "2500.00", "1800.00")))
                .contains(bob("700.00"));
    }

    @Test
    @DisplayName("limite · agotada o ya pasada queda 0.00, nunca un negativo; un centavo es un centavo")
    void agotada() {
        assertThat(queda("0.01", tope("DIA", "1000.00", "1000.00"))).contains(bob("0.00"));
        assertThat(queda("0.01", tope("DIA", "1000.00", "1200.00"))).contains(bob("0.00"));
        assertThat(queda("0.02", tope("DIA", "1000.00", "999.99"))).contains(bob("0.01"));
    }

    @Test
    @DisplayName("limite · sin operaciones por hacer en otra ventana queda 0.00, aunque sobre importe")
    void sinOperacionesEnOtraVentana() {
        var mes = new Tope("RETIRO", "MES", Optional.of(bob("9000.00")), Optional.of(3), bob("30.00"), 3);
        assertThat(queda("900.00", tope("DIA", "1000.00", "200.00"), mes)).contains(bob("0.00"));
    }

    @Test
    @DisplayName("invalido · si entra, si freno la cantidad o si no hay tope cargado, no se dice ningun importe")
    void sinImporte() {
        assertThat(queda("10.00", tope("DIA", "1000.00", "0.00"))).isEmpty();
        assertThat(queda("10.00")).isEmpty();
        assertThat(queda(
                        "10.00",
                        new Tope("RETIRO", "DIA", Optional.of(bob("1000.00")), Optional.of(3), bob("30.00"), 3)))
                .isEmpty();
    }
}
