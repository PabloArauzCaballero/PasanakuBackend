package bo.aportaya.tarifas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.FuenteDeTipoDeCambio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D14 (Pablo, 2026-12-08): el tipo de cambio del tarifario es el OFICIAL del BCB, con fecha y fuente en cada calculo.
 *
 * <p>La fuente es un DOBLE declarado ({@link FuenteDeTipoDeCambio} implementada aca por una lambda): ninguna cotizacion
 * de este archivo es real. Las tasas son SINTETICAS y estan elegidas para que la cuenta se vea (2,00 y 7,00); no son el
 * valor del BCB y nadie debe leerlas como tal. Se ejercitan los tres niveles del contrato de la fuente: correcto,
 * limite (fecha de hoy, el ultimo dia tolerado, redondeo al medio) e invalido (sin cotizacion, otra fuente, futura,
 * vencida, par equivocado, la fuente que lanza una excepcion).
 */
@DisplayName("D14 · conversion con el tipo de cambio oficial (fuente = doble declarado)")
class ConversionConTipoDeCambioOficialTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 8);
    private final ConversionConTipoDeCambioOficial conversion = new ConversionConTipoDeCambioOficial("BCB", 5);

    private static FuenteDeTipoDeCambio fuente(String tasa, LocalDate fecha, String nombre) {
        return (origen, destino, hasta) ->
                Optional.of(new TipoDeCambioOficial(origen, destino, new BigDecimal(tasa), fecha, nombre));
    }

    private static Dinero usd(String monto) {
        return Dinero.de(monto, Moneda.USD);
    }

    // ---- correcto ----

    @Test
    @DisplayName("correcto · convierte con la tasa de la fuente y devuelve la fecha y la fuente usadas")
    void convierte() {
        var r = conversion.convertir(usd("10.00"), Moneda.BOB, HOY, fuente("2.000000", HOY, "BCB"));

        assertThat(r.convertido()).isEqualTo(Dinero.de("20.00", Moneda.BOB));
        assertThat(r.origen()).isEqualTo(usd("10.00"));
        assertThat(r.tipoDeCambio().fuente()).isEqualTo("BCB");
        assertThat(r.tipoDeCambio().fecha()).isEqualTo(HOY);
        assertThat(r.tipoDeCambio().detalle()).isEqualTo("BCB · 2026-12-08 · 1 USD = 2.000000 BOB");
    }

    // ---- limite ----

    @Test
    @DisplayName("limite · el ultimo dia tolerado de antiguedad todavia sirve")
    void ultimoDiaTolerado() {
        var r = conversion.convertir(usd("1.00"), Moneda.BOB, HOY, fuente("7.000000", HOY.minusDays(5), "BCB"));
        assertThat(r.convertido()).isEqualTo(Dinero.de("7.00", Moneda.BOB));
    }

    @Test
    @DisplayName("limite · redondeo HALF_EVEN a 2 decimales: 0,25 → 0,2 y 0,35 → 0,4 (el medio va al par)")
    void redondeoAlMedio() {
        var f = fuente("0.500000", HOY, "BCB");
        assertThat(conversion
                        .convertir(usd("0.50"), Moneda.BOB, HOY, f)
                        .convertido()
                        .monto())
                .isEqualByComparingTo("0.25");
        // 3,01 * 0,5 = 1,505 → HALF_EVEN a 2 decimales = 1,50; 3,03 * 0,5 = 1,515 → 1,52
        assertThat(conversion
                        .convertir(usd("3.01"), Moneda.BOB, HOY, f)
                        .convertido()
                        .monto())
                .isEqualByComparingTo("1.50");
        assertThat(conversion
                        .convertir(usd("3.03"), Moneda.BOB, HOY, f)
                        .convertido()
                        .monto())
                .isEqualByComparingTo("1.52");
    }

    @Test
    @DisplayName("limite · el importe cero convierte a cero y conserva la fecha y la fuente")
    void cero() {
        var r = conversion.convertir(usd("0.00"), Moneda.BOB, HOY, fuente("7.000000", HOY, "BCB"));
        assertThat(r.convertido().esCero()).isTrue();
        assertThat(r.tipoDeCambio().fuente()).isEqualTo("BCB");
    }

    // ---- invalido ----

    private void rechaza(FuenteDeTipoDeCambio f, String motivo) {
        assertThatThrownBy(() -> conversion.convertir(usd("10.00"), Moneda.BOB, HOY, f))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining(motivo)
                .satisfies(e ->
                        assertThat(((ErrorDeNegocio) e).codigo().toString()).contains("AP-CU30-05"));
    }

    @Test
    @DisplayName("invalido · sin cotizacion cargada: AP-CU30-05 y nada inventado")
    void sinCotizacion() {
        rechaza((o, d, h) -> Optional.empty(), "no hay tipo de cambio oficial cargado");
    }

    @Test
    @DisplayName("invalido · una cotizacion de otra fuente (MANUAL no es el oficial) se rechaza")
    void otraFuente() {
        rechaza(fuente("2.000000", HOY, "MANUAL"), "fuente oficial configurada");
    }

    @Test
    @DisplayName("invalido · fecha futura y fecha vencida (un dia mas que la antiguedad maxima)")
    void fechas() {
        rechaza(fuente("2.000000", HOY.plusDays(1), "BCB"), "fecha futura");
        rechaza(fuente("2.000000", HOY.minusDays(6), "BCB"), "vencido");
    }

    @Test
    @DisplayName("invalido · el par de monedas equivocado (la fuente devuelve BOB→USD cuando se pidio USD→BOB)")
    void parEquivocado() {
        rechaza(
                (o, d, h) ->
                        Optional.of(new TipoDeCambioOficial(Moneda.BOB, Moneda.USD, new BigDecimal("0.5"), HOY, "BCB")),
                "otro par");
    }

    @Test
    @DisplayName("invalido · la fuente falla o devuelve una tasa que no cumple el contrato: falla cerrado, no 500")
    void fuenteRota() {
        rechaza(
                (o, d, h) -> {
                    throw new IllegalStateException("la fuente no responde");
                },
                "no respondio algo valido");
        rechaza((o, d, h) -> Optional.of(new TipoDeCambioOficial(o, d, BigDecimal.ZERO, HOY, "BCB")), "no respondio");
    }

    @Test
    @DisplayName("invalido · el valor del tipo no puede ser cero, negativo, con mas de 6 decimales ni sin fuente")
    void contratoDelValor() {
        assertThatThrownBy(() -> new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, BigDecimal.ZERO, HOY, "BCB"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, new BigDecimal("-1"), HOY, "BCB"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, new BigDecimal("1.0000001"), HOY, "BCB"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TipoDeCambioOficial(Moneda.USD, Moneda.BOB, BigDecimal.ONE, HOY, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TipoDeCambioOficial(Moneda.USD, Moneda.USD, BigDecimal.ONE, HOY, "BCB"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("invalido · sin fuente configurada el servicio no se construye: no hay valor por omision")
    void sinFuenteConfigurada() {
        assertThatThrownBy(() -> new ConversionConTipoDeCambioOficial(" ", 5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConversionConTipoDeCambioOficial("BCB", -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
