package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-215 · el banco devuelve una entrega cuando el grupo ya se repartio: esa plata tiene dueño. Datos sinteticos. */
class CU215EntregaDevueltaTest extends BaseDeReparto {

    @Test
    @DisplayName(
            "Dado un grupo con pagos que esperan plata · Cuando el banco devuelve una entrega · Entonces esa plata no paga lo de otros, y alcanza para pagarla de nuevo")
    void loDevueltoNoPagaLoDeOtros() {
        var c = cicloConRetiro();
        entregar(entrega(java.util.UUID.randomUUID(), c.a().grupo(), "150.00", "0.00"));
        assertThat(repartir(aviso(c, "100.00")).pagados()).isZero();

        devolver(devolucion(c.entregaA(), c.a().grupo(), 1, "300.00", "0.00"));

        assertThat(reintentar(c.a().grupo())).isZero();
        assertThat(estadoDe(c.entregaB())).isEqualTo("PENDIENTE:SIN_PLATA_EN_EL_GRUPO");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("350.00");

        entregar(pago(c.entregaA(), c.a().grupo(), 2, "300.00", "0.00"));
        procesar(cobrado(c.a(), "150.00"));

        assertThat(reintentar(c.a().grupo())).isEqualTo(2);
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo repartido · Cuando el banco devuelve una entrega y se vuelve a pagar · Entonces nunca figura como plata sin dueño")
    void noQuedaSinDueno() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));

        devolver(devolucion(c.entregaA(), c.a().grupo(), 1, "300.00", "0.00"));
        reintentar(c.a().grupo());
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("300.00");
        assertThat(sinDueno(c)).isEqualByComparingTo("0.00");

        // Se paga, vuelve otra vez y sigue siendo una sola entrega por pagar.
        entregar(pago(c.entregaA(), c.a().grupo(), 2, "300.00", "0.00"));
        devolver(devolucion(c.entregaA(), c.a().grupo(), 2, "300.00", "0.00"));
        procesar(cobrado(c.a(), "40.00"));
        reintentar(c.a().grupo());
        assertThat(sinDueno(c)).as("solo lo que de verdad no es de nadie").isEqualByComparingTo("40.00");
    }

    private static BigDecimal sinDueno(Ciclo c) {
        return dslFixtura
                .fetchOne(
                        "SELECT queda_sin_dueno FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ?",
                        c.a().grupo())
                .get(0, BigDecimal.class);
    }
}
