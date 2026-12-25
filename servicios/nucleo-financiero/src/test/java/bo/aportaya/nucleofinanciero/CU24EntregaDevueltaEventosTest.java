package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El banco devolvio una entrega ya asentada: {@code entregas.entrega_reversada} deja un contra-asiento, y el pago nuevo de la misma
 * entrega se asienta otra vez. El evento tiene la forma del pacto {@code entregas-nucleo-financiero-entrega-reversada.json}.
 */
class CU24EntregaDevueltaEventosTest extends BaseDeEventosDeAsientos {

    private static final String PAGO = "entregas.desembolso_acreditado";
    private static final String DEVOLUCION = "entregas.entrega_reversada";

    @BeforeAll
    static void mapeoDelDesembolso() {
        String codigo = "L.DEV.BOB." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.cuentaDeMovimiento(codigo, "ACTIVO", "DEUDORA", "BOB");
        MAPEO.put("DESEMBOLSO_CONFIRMADO.BOB", codigo);
    }

    private EventoDePrueba pago(UUID entrega) {
        return new EventoDePrueba(PAGO, entrega, "POZO_GRUPO", "DESEMBOLSO_CONFIRMADO", "6000.00");
    }

    private EventoDePrueba devolucion(UUID entrega, String monto) {
        return new EventoDePrueba(DEVOLUCION, entrega, "DESEMBOLSO_CONFIRMADO", "POZO_GRUPO", monto);
    }

    private record EventoDePrueba(String tipo, UUID entrega, String debe, String haber, String monto) {}

    private bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Salida consumir(UUID id, EventoDePrueba e) {
        return procesar(evento(id, e.tipo(), carga("ENTREGA", e.entrega(), e.debe(), e.haber(), e.monto(), "BOB")));
    }

    private BigDecimal neto(UUID entrega) {
        return dsl.fetchOne(
                        """
                        SELECT COALESCE(SUM(m.debe - m.haber), 0)
                          FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = ? AND c.codigo = ?""",
                        entrega,
                        MAPEO.get("DESEMBOLSO_CONFIRMADO.BOB"))
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "compensa: la devolución deja un contra-asiento una sola vez, y el pago nuevo de la misma entrega se asienta de nuevo")
    void devolucionYPagoNuevo() {
        UUID entrega = UUID.randomUUID();
        consumir(UUID.randomUUID(), pago(entrega));
        assertThat(neto(entrega)).isEqualByComparingTo("-6000.00");

        UUID aviso = UUID.randomUUID();
        assertThat(consumir(aviso, devolucion(entrega, "6000.00")).resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(consumir(aviso, devolucion(entrega, "6000.00")).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(neto(entrega)).isZero();

        assertThat(consumir(UUID.randomUUID(), pago(entrega)).resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(neto(entrega)).isEqualByComparingTo("-6000.00");
        assertThat(asientos(entrega)).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolución antes que el asiento que reversa se rechaza sin marcarse (AP-CU24-06) y entra al reintentar")
    void antesQueElAsiento() {
        UUID entrega = UUID.randomUUID();
        UUID aviso = UUID.randomUUID();
        assertThatThrownBy(() -> consumir(aviso, devolucion(entrega, "6000.00")))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-06"));
        assertThat(marcas(aviso)).isZero();

        consumir(UUID.randomUUID(), pago(entrega));
        assertThat(consumir(aviso, devolucion(entrega, "6000.00")).resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(neto(entrega)).isZero();
    }

    @Test
    @DisplayName("rechaza una devolución que no es el inverso exacto del asiento (AP-CU24-05): el libro no cambia")
    void importeDistinto() {
        UUID entrega = UUID.randomUUID();
        consumir(UUID.randomUUID(), pago(entrega));
        assertThatThrownBy(() -> consumir(UUID.randomUUID(), devolucion(entrega, "5999.99")))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(neto(entrega)).isEqualByComparingTo("-6000.00");
    }
}
