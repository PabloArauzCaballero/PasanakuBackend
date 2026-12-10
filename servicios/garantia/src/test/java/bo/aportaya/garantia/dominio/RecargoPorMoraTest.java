package bo.aportaya.garantia.dominio;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S3.M4 · el calculo y los asientos del recargo, con tasa y topes SINTETICOS (D32: los fija Pablo). */
class RecargoPorMoraTest {

    private static Dinero bob(String m) {
        return Dinero.de(m, BOB);
    }

    @Test
    @DisplayName(
            "correcto · 1.25 % de 500.00 = 6.25; asiento D cuenta por cobrar / H fondo del grupo (D34); contra-asiento exacto al reves")
    void correcto() {
        var r = RecargoPorMora.calcular(
                bob("500.00"), new BigDecimal("1.25"), "PORCENTAJE_DE_LA_CUOTA", new BigDecimal("10.00"));

        assertThat(r.monto()).isEqualTo(bob("6.25"));
        assertThat(r.topado()).isFalse();
        assertThat(r.asiento().get(0))
                .containsEntry("cuenta", "CUENTA_POR_COBRAR_AL_MOROSO")
                .containsEntry("debe", "6.25");
        assertThat(r.asiento().get(1))
                .containsEntry("cuenta", "FONDO_DEL_GRUPO")
                .containsEntry("haber", "6.25");
        assertThat(r.contraAsiento().get(0))
                .containsEntry("cuenta", "FONDO_DEL_GRUPO")
                .containsEntry("debe", "6.25");
        assertThat(r.contraAsiento().get(1))
                .containsEntry("cuenta", "CUENTA_POR_COBRAR_AL_MOROSO")
                .containsEntry("haber", "6.25");
        // El recargo nunca llega a cuentas de la empresa ni de sistema: solo el fondo del grupo y la cuenta por cobrar.
        assertThat(r.asiento())
                .allSatisfy(p -> assertThat(AporteAlFondo.CUENTAS_DEL_MODELO_A).contains((String) p.get("cuenta")));
        assertThat(r.asiento()).noneMatch(p -> AporteAlFondo.POZO_DEL_GRUPO.equals(p.get("cuenta")));
    }

    @Test
    @DisplayName(
            "limite · el tope corta (3 % de tasa, la maxima, topa al 1 % y a un monto fijo), redondea hacia abajo, tasa cero no asienta")
    void limite() {
        var porPorcentaje = RecargoPorMora.calcular(
                bob("500.00"), new BigDecimal("3"), "PORCENTAJE_DE_LA_CUOTA", new BigDecimal("1.00"));
        assertThat(porPorcentaje.monto()).isEqualTo(bob("5.00"));
        assertThat(porPorcentaje.topado()).isTrue();

        var porMonto = RecargoPorMora.calcular(bob("500.00"), new BigDecimal("3"), "MONTO", new BigDecimal("12.34"));
        assertThat(porMonto.monto()).isEqualTo(bob("12.34"));

        var abajo = RecargoPorMora.calcular(bob("333.33"), new BigDecimal("1.25"), "MONTO", new BigDecimal("100"));
        assertThat(abajo.monto()).isEqualTo(bob("4.16")); // 4.166625 → 4.16, el centavo no se redondea a favor

        var cero = RecargoPorMora.calcular(bob("500.00"), BigDecimal.ZERO, "MONTO", new BigDecimal("100"));
        assertThat(cero.asiento()).isEmpty();
        assertThat(cero.contraAsiento()).isEmpty();

        // D34 · la tasa maxima (3 %) pasa y un tope mayor que la cuota se corta en la cuota (art. 534).
        var enElTecho = RecargoPorMora.calcular(bob("500.00"), new BigDecimal("3"), "MONTO", new BigDecimal("9999"));
        assertThat(enElTecho.monto()).isEqualTo(bob("15.00"));
        var cuotaChica = RecargoPorMora.calcular(bob("0.10"), new BigDecimal("3"), "MONTO", new BigDecimal("9999"));
        assertThat(cuotaChica.monto().esMayorQue(bob("0.10"))).isFalse();
    }

    @Test
    @DisplayName("invalido · D34: una tasa de 3,01 % mensual se rechaza (art. 409 del Codigo Civil)")
    void tasaPorEncimaDelTopeLegal() {
        assertThatThrownBy(() -> RecargoPorMora.calcular(
                        bob("500.00"), new BigDecimal("3.01"), "PORCENTAJE_DE_LA_CUOTA", new BigDecimal("10")))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("3 %");
    }

    @Test
    @DisplayName("invalido · cuota o tasa o tope negativos y unidad de tope desconocida se rechazan")
    void invalido() {
        var uno = BigDecimal.ONE;
        assertThatThrownBy(() -> RecargoPorMora.calcular(bob("-1.00"), uno, "MONTO", uno))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> RecargoPorMora.calcular(bob("1.00"), new BigDecimal("-1"), "MONTO", uno))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> RecargoPorMora.calcular(bob("1.00"), uno, "MONTO", new BigDecimal("-1")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> RecargoPorMora.calcular(bob("1.00"), uno, "CUOTAS_IMPAGAS", uno))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("DECISION_REQUIRED");
    }
}
