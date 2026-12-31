package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.RepartoDelCierreA5;
import bo.aportaya.garantia.dominio.RepartoDelCierreA5.Persona;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-056 A5, la cuenta sola. */
class RepartoDelCierreA5Test {

    private static Persona persona(String aportado, String deuda, int orden) {
        return new Persona(UUID.randomUUID(), Dinero.de(aportado, Moneda.BOB), Dinero.de(deuda, Moneda.BOB), 1, orden);
    }

    private static List<String> devuelto(Persona... personas) {
        return RepartoDelCierreA5.calcular(List.of(personas), Moneda.BOB).lineas().stream()
                .map(l -> l.aDevolver().monto().toPlainString())
                .toList();
    }

    @Test
    @DisplayName("cuadre: lo devuelto es lo aportado menos las deudas")
    void cuadra() {
        assertThat(devuelto(persona("100.00", "50.00", 1), persona("100.00", "0.00", 2)))
                .containsExactly("50.00", "100.00");
        assertThat(devuelto(persona("100.00", "130.00", 1), persona("100.00", "0.00", 2)))
                .containsExactly("0.00", "70.00");
    }

    @Test
    @DisplayName("limite: nadie paga mas de lo que puso; lo que no alcanza se reparte entre los demas")
    void nadieQuedaEnNegativo() {
        assertThat(devuelto(persona("100.00", "210.00", 1), persona("10.00", "0.00", 2), persona("200.00", "0.00", 3)))
                .containsExactly("0.00", "0.00", "100.00");
    }

    @Test
    @DisplayName("rechaza: lo incobrable mayor que lo que pusieron los cumplidores no se cierra solo")
    void sinConQueCerrar() {
        assertThatThrownBy(() -> devuelto(persona("100.00", "300.00", 1), persona("100.00", "0.00", 2)))
                .hasMessageContaining("quien lo absorbe");
    }
}
