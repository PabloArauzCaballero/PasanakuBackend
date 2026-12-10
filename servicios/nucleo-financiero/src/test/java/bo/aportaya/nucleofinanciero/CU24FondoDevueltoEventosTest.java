package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D24 · La devolucion del fondo de garantia llega al mayor: {@code garantia.fondo_devuelto} trae el asiento propuesto
 * (D reserva del fondo / H saldo de usuarios) y nucleo-financiero lo asienta UNA vez. El productor (garantia) es un doble
 * de CONTRATO: la carga tiene la forma de {@code AsientoDeDevolucionDelFondo.comoCarga} (su prueba vive en garantia).
 * Importes y cuentas sinteticos.
 */
class CU24FondoDevueltoEventosTest extends BaseDeEventosDeAsientos {

    @BeforeAll
    static void mapeoDelSaldoDeUsuarios() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        fixtura.cuentaDeMovimiento("L.USU.BOB." + s, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("SALDO_USUARIOS.BOB", "L.USU.BOB." + s);
    }

    private JsonNode devolucion(UUID fondo, String total) {
        return carga("AJUSTE", fondo, "FONDO_DE_GARANTIA", "SALDO_USUARIOS", total, "BOB");
    }

    private BigDecimal saldoDeLaReserva() {
        var f = dsl.fetchOne(
                """
                SELECT COALESCE(SUM(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE c.codigo = ?
                """,
                MAPEO.get("FONDO_DE_GARANTIA.BOB"));
        return (BigDecimal) f.get(0);
    }

    @Test
    @DisplayName(
            "Dado un evento de devolución del fondo de garantía con su asiento propuesto · Cuando se consume dos veces · Entonces existe un solo asiento que saca la reserva del fondo y cuadra")
    void laDevolucionSeAsientaUnaVez() {
        UUID fondo = UUID.randomUUID();
        var e = evento(UUID.randomUUID(), "garantia.fondo_devuelto", devolucion(fondo, "40.00"));
        BigDecimal antes = saldoDeLaReserva();

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(fondo)).isEqualTo(1);
        int tras2Veces = asientos(fondo);
        var f = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber), count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                primera.asientoId().orElseThrow());
        assertThat(f.get(0).toString()).isEqualTo("40.00").isEqualTo(f.get(1).toString());
        // Cuadre desde el mayor: la reserva del fondo baja exactamente lo devuelto.
        assertThat(antes.subtract(saldoDeLaReserva())).isEqualByComparingTo("40.00");

        // Reversa: el contra-asiento enlaza al original y deja la reserva donde estaba (el original no se toca).
        var reversa = procesar(evento(UUID.randomUUID(), "garantia.fondo_devuelto_reversada", inversa(fondo, "40.00")));
        assertThat(reversa.resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(saldoDeLaReserva()).isEqualByComparingTo(antes);
        System.out.println("ASIENTO | garantia.fondo_devuelto | debe=" + f.get(0) + " haber=" + f.get(1) + " lineas="
                + f.get(2) + " | consumido 2 veces -> asientos=" + tras2Veces + " | reserva " + antes + " -> "
                + antes.subtract(new BigDecimal("40.00")) + " | contra-asiento -> " + saldoDeLaReserva());
    }

    private JsonNode inversa(UUID fondo, String total) {
        return carga("AJUSTE", fondo, "SALDO_USUARIOS", "FONDO_DE_GARANTIA", total, "BOB");
    }

    @Test
    @DisplayName(
            "Dado un evento de devolución del fondo de un fondo cerrado en cero · Cuando se consume · Entonces no se registra ningún asiento")
    void fondoEnCero() {
        UUID fondo = UUID.randomUUID();
        var vacio = JSON.createObjectNode();
        vacio.putObject("asiento")
                .put("origenTipo", "AJUSTE")
                .put("origenId", fondo.toString())
                .putArray("partidas");
        assertThat(procesar(evento(UUID.randomUUID(), "garantia.fondo_devuelto", vacio))
                        .resultado())
                .isEqualTo(Resultado.SIN_ASIENTO);
        assertThat(asientos(fondo)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un evento de devolución del fondo cuya cuenta de saldo de usuarios no tiene código en el plan · Cuando se consume · Entonces se rechaza con AP-CU24-02 sin asiento ni marca")
    void sinMapeo() {
        UUID fondo = UUID.randomUUID();
        var e = evento(UUID.randomUUID(), "garantia.fondo_devuelto", devolucion(fondo, "40.00"));
        String guardado = MAPEO.remove("SALDO_USUARIOS.BOB");
        try {
            assertThatThrownBy(() -> procesar(e))
                    .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
        } finally {
            MAPEO.put("SALDO_USUARIOS.BOB", guardado);
        }
        assertThat(asientos(fondo)).isZero();
        assertThat(marcas(e.eventoId())).isZero();
    }
}
