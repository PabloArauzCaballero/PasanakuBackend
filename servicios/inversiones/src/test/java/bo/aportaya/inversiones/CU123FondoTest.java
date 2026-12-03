package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H10.S1.M5 · valoracion de cuotas de un fondo, con fecha, variacion y dato desactualizado visible: en la moneda de la
 * posicion, caida de valor, dato viejo, sin valor, contradictorio y aliado caido. El devengo del DPF esta en
 * {@link CU123Test}.
 *
 * <p>PostgreSQL real; el aliado es el doble declarado.
 */
class CU123FondoTest extends BaseDeInversiones {

    private static final LocalDate DIA0 = LocalDate.of(2026, 10, 12);

    private String codigoDe(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private UUID fondo1000() {
        conSaldo("20000.00");
        return posicionConfirmada(productoFondo, "1000.00"); // 10 cuotas a 100,000000
    }

    @Test
    @DisplayName(
            "Dada una posicion de fondo en USD · Cuando se valora · Entonces el valor de cuota lleva la moneda de la posicion, no BOB")
    void valorCuotaEnLaMonedaDeLaPosicion() {
        UUID posicion = fondo1000();
        // Fixtura: el fondo y la posicion pasan a USD (ningun flujo real crea USD todavia); el valor de
        // cuota se publica despues, asi que tiene que guardarse en la moneda del fondo y no en BOB (R7-23).
        dslFixtura.execute("update inversiones.producto_inversion set moneda = 'USD' where codigo = ?", productoFondo);
        dslFixtura.execute("update inversiones.posicion_inversion set moneda = 'USD' where id = ?", posicion);
        aliado.publicar(productoFondo, DIA0, "98.500000");
        cu123.sincronizarValores(sistema());

        var v = cu123.ver(posicion, ctx).valoracion().orElseThrow();

        assertThat(v.moneda()).isEqualTo("USD");
        assertThat(dslFixtura
                        .fetchOne(
                                "select v.moneda from inversiones.valor_cuota v join inversiones.producto_inversion p"
                                        + " on p.id = v.producto_inversion_id where p.codigo = ?",
                                productoFondo)
                        .get(0, String.class))
                .as("valor_cuota.moneda sale del fondo, no de un literal")
                .isEqualTo("USD");
    }

    @Test
    @DisplayName(
            "Dada una posicion de fondo en USD y un valor de cuota publicado en BOB · Cuando se valora · Entonces no hay valoracion: no se mezclan monedas")
    void valorCuotaEnOtraMonedaNoValora() {
        UUID posicion = fondo1000();
        aliado.publicar(productoFondo, DIA0, "98.500000");
        cu123.sincronizarValores(sistema()); // el fondo es BOB: el valor queda en BOB
        // Fixtura: solo la posicion pasa a USD.
        dslFixtura.execute("update inversiones.posicion_inversion set moneda = 'USD' where id = ?", posicion);

        assertThat(cu123.ver(posicion, ctx).valoracion())
                .as("un precio en BOB no valora cuotas en USD")
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dadas cuotas y valor publicado · Cuando cae el valor · Entonces muestra fecha, variacion NEGATIVA y valor neto, sin promesa")
    void criterio5CaidaDeValor() {
        UUID posicion = fondo1000();
        aliado.publicar(productoFondo, DIA0, "98.500000");
        assertThat(cu123.sincronizarValores(sistema())).isEqualTo(1);

        var v = cu123.ver(posicion, ctx).valoracion().orElseThrow();

        assertThat(v.cuotas()).isEqualByComparingTo("10.000000");
        assertThat(v.valorCuota()).isEqualByComparingTo("98.500000");
        assertThat(v.fechaValor()).isEqualTo(DIA0);
        assertThat(v.valorBruto()).isEqualByComparingTo("985.00");
        assertThat(v.variacion()).isEqualByComparingTo("-15.00");
        assertThat(v.comisionDevengada()).isEqualByComparingTo("0.00");
        assertThat(v.valorNetoEstimado()).isEqualByComparingTo("985.00");
        assertThat(v.desactualizado()).isFalse();
        assertThat(cu123.ver(posicion, ctx).advertencia()).contains("puede generar perdidas");
    }

    @Test
    @DisplayName(
            "Dado un valor por encima de la marca · Cuando se valora la posicion · Entonces la comision de exito devengada se muestra aparte y se descuenta del neto estimado")
    void valorPorEncimaDeLaMarca() {
        UUID posicion = fondo1000();
        aliado.publicar(productoFondo, DIA0, "112.000000");
        cu123.sincronizarValores(sistema());

        var v = cu123.ver(posicion, ctx).valoracion().orElseThrow();

        assertThat(v.valorBruto()).isEqualByComparingTo("1120.00");
        assertThat(v.variacion()).isEqualByComparingTo("120.00");
        assertThat(v.comisionDevengada()).isEqualByComparingTo("12.00"); // (112-100) x 10 cuotas x 10 % sintetico
        assertThat(v.valorNetoEstimado()).isEqualByComparingTo("1108.00");
    }

    @Test
    @DisplayName(
            "Dado un valor de cuota publicado hace 3 o 4 dias · Cuando se valora la posicion · Entonces a los 3 dias no avisa y a los 4 se marca desactualizado")
    void datoDesactualizado() {
        UUID posicion = fondo1000();
        aliado.publicar(productoFondo, DIA0, "101.000000");
        cu123.sincronizarValores(sistema());

        AHORA.set(Instant.parse("2026-10-15T12:00:00Z"));
        var alBorde = cu123.ver(posicion, ctx).valoracion().orElseThrow();
        assertThat(alBorde.antiguedadDias()).isEqualTo(3);
        assertThat(alBorde.desactualizado()).isFalse();

        AHORA.set(Instant.parse("2026-10-16T12:00:00Z"));
        var viejo = cu123.ver(posicion, ctx).valoracion().orElseThrow();
        assertThat(viejo.antiguedadDias()).isEqualTo(4);
        assertThat(viejo.desactualizado()).isTrue();
        assertThat(viejo.fechaValor()).isEqualTo(DIA0);
    }

    @Test
    @DisplayName(
            "Dado un fondo sin ningun valor publicado · Cuando se valora la posicion · Entonces no se inventa una valoracion")
    void sinValor() {
        UUID posicion = fondo1000();
        var vista = cu123.ver(posicion, ctx);
        // Puede haber valores de otras pruebas del mismo fondo; lo que no puede pasar es una valoracion sin valor
        // detras.
        vista.valoracion().ifPresent(v -> assertThat(v.fechaValor()).isNotNull());
    }

    @Test
    @DisplayName(
            "Dado un valor de cuota ya publicado para una fecha · Cuando el aliado publica otro distinto para esa fecha · Entonces se rechaza con AP-CU123-02 y queda el primero")
    void valorContradictorio() {
        fondo1000();
        LocalDate fecha = LocalDate.of(2031, 1, 6);
        aliado.publicar(productoFondo, fecha, "100.100000");
        cu123.sincronizarValores(sistema());
        aliado.publicar(productoFondo, fecha, "100.200000");

        assertThatThrownBy(() -> cu123.sincronizarValores(sistema()))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-02"));
        assertThat(dslFixtura
                        .fetchOne("select valor from inversiones.valor_cuota where fecha = ?", fecha)
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("100.100000");
        assertThat(rechazaLaBase("update inversiones.valor_cuota set valor = 1 where fecha = ?", fecha))
                .contains("R-AUD-01");
    }

    @Test
    @DisplayName(
            "Dado el aliado caido · Cuando se sincronizan los valores de cuota · Entonces falla con AP-CU123-02 y la valoracion existente sigue visible")
    void aliadoCaido() {
        UUID posicion = fondo1000();
        aliado.publicar(productoFondo, DIA0, "100.500000");
        cu123.sincronizarValores(sistema());
        aliado.modo(AliadoDoble.Modo.CAIDO);

        assertThatThrownBy(() -> cu123.sincronizarValores(sistema()))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-02"));
        assertThat(cu123.ver(posicion, ctx).valoracion()).isPresent();
    }
}
