package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.PonerAlDiaElLibro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-210 · una anulacion se sigue igual que un alta: hasta que el libro responde con su contra-asiento, se cuenta y se dice. */
class CU210AnulacionEnElLibroTest extends EscenarioDeAnulacion {

    private final PonerAlDiaElLibro puesta = new PuestaAlDiaDeEnsayo();

    private int sinContraAsiento() {
        return puesta.controlar(aprobador).sinAsiento().stream()
                .filter(f -> "ANULACION".equals(f.hecho()))
                .mapToInt(f -> f.cuantos())
                .sum();
    }

    private void publicadoHaceUnMes(UUID documento) {
        dslFixtura.execute(
                """
                UPDATE erp.evento_dominio SET estado = 'PUBLICADO', ocurrido_en = now() - interval '30 days',
                       publicado_en = now() - interval '30 days'
                 WHERE agregado_id = ? AND tipo LIKE 'erp.hecho_contable%'
                """,
                documento);
    }

    private String estadoDe(String tipo, UUID documento) {
        return dslFixtura
                .fetchOne("SELECT estado FROM erp.evento_dominio WHERE tipo = ? AND agregado_id = ?", tipo, documento)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "reintento · la anulacion sin respuesta se cuenta y vuelve a salir aunque el original tenga su asiento")
    void anulacionSinRespuesta() {
        UUID factura = aprobada(factura("20.00", enPeriodo(3))).facturaId();
        enlazar("FACTURA_PROVEEDOR", factura, "FACTURA_APROBADA");
        anular(Tipo.FACTURA, factura);
        publicadoHaceUnMes(factura);
        int antes = sinContraAsiento();
        assertThat(antes).isPositive();

        puesta.reenviar(6, aprobador);

        assertThat(estadoDe("erp.hecho_contable_anulado", factura)).isEqualTo("PENDIENTE");
        assertThat(estadoDe("erp.hecho_contable", factura))
                .as("el original ya tiene su asiento")
                .isEqualTo("PUBLICADO");
        enlazar("FACTURA_PROVEEDOR", factura, "ANULACION");
        assertThat(sinContraAsiento()).isEqualTo(antes - 1);
        publicadoHaceUnMes(factura);
        puesta.reenviar(6, aprobador);
        assertThat(estadoDe("erp.hecho_contable_anulado", factura)).isEqualTo("PUBLICADO");
    }

    @Test
    @DisplayName("cuadre · la factura, el pago y la cuenta anulados lo dicen hasta que llega su contra-asiento")
    void loDicenLosListados() {
        UUID factura = aprobada(factura("30.00", enPeriodo(3))).facturaId();
        pagar(pago(factura, "30.00"));
        UUID pago = pagoDe(factura);
        assertThat(pagoSinContraAsiento(factura)).as("vigente").isFalse();
        anular(Tipo.PAGO, pago);
        assertThat(pagoSinContraAsiento(factura)).isTrue();
        enlazar("PAGO_PROVEEDOR", pago, "ANULACION");
        assertThat(pagoSinContraAsiento(factura)).isFalse();

        assertThat(facturaSinContraAsiento(factura)).as("vigente").isFalse();
        anular(Tipo.FACTURA, factura);
        assertThat(facturaSinContraAsiento(factura)).isTrue();
        enlazar("FACTURA_PROVEEDOR", factura, "ANULACION");
        assertThat(facturaSinContraAsiento(factura)).isFalse();

        UUID cuenta = transaccion.execute(t -> cobroCU.abrir(
                new bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta(
                        "OTRO", UUID.randomUUID(), null, new BigDecimal("9.00"), "BOB", LocalDate.now()),
                cargador));
        anular(Tipo.CUENTA_POR_COBRAR, cuenta);
        assertThat(cuentaSinContraAsiento(cuenta)).isTrue();
        enlazar("CUENTA_POR_COBRAR", cuenta, "ANULACION");
        assertThat(cuentaSinContraAsiento(cuenta)).isFalse();
    }

    @Test
    @DisplayName("cuadre · lo que se anulo sin haberse informado no espera ningun contra-asiento")
    void nuncaInformada() {
        UUID factura = transaccion
                .execute(t -> facturaCU.registrar(factura("5.00", enPeriodo(3)), cargador))
                .facturaId();
        anular(Tipo.FACTURA, factura);
        assertThat(facturaSinContraAsiento(factura)).isFalse();
    }

    private static Filtro<LocalDate> todos() {
        return new Filtro<>(List.of(), Optional.empty(), Optional.empty(), 5000);
    }

    private boolean facturaSinContraAsiento(UUID id) {
        return transaccion.execute(t -> listadosCU.facturas(todos(), aprobador)).items().stream()
                .filter(f -> f.facturaProveedorId().equals(id))
                .findFirst()
                .orElseThrow()
                .anulacionSinAsentar();
    }

    private boolean cuentaSinContraAsiento(UUID id) {
        return transaccion.execute(t -> listadosCU.cuentasPorCobrar(todos(), aprobador)).items().stream()
                .filter(c -> c.cuentaPorCobrarId().equals(id))
                .findFirst()
                .orElseThrow()
                .anulacionSinAsentar();
    }

    private boolean pagoSinContraAsiento(UUID factura) {
        return transaccion.execute(t -> cu210.pagosDe(factura, pide)).get(0).anulacionSinAsentar();
    }

    private int revertidos(String origen) {
        return puesta.controlar(aprobador).revertidosEnElLibro().stream()
                .filter(f -> origen.equals(f.hecho()))
                .mapToInt(f -> f.cuantos())
                .sum();
    }

    @Test
    @DisplayName("cuadre · un documento vigente con su asiento revertido a mano se cuenta hasta que se anula aca")
    void revertidoAMano() {
        UUID factura = aprobada(factura("30.00", enPeriodo(3))).facturaId();
        pagar(pago(factura, "30.00"));
        UUID pago = pagoDe(factura);
        int pagos = revertidos("PAGO_PROVEEDOR");
        int facturas = revertidos("FACTURA_PROVEEDOR");

        enlazar("PAGO_PROVEEDOR", pago, "ANULACION");
        assertThat(revertidos("PAGO_PROVEEDOR")).isEqualTo(pagos + 1);
        pedir(Tipo.PAGO, pago, pide);
        assertThat(revertidos("PAGO_PROVEEDOR")).as("pedida, todavia vigente").isEqualTo(pagos + 1);
        resolver(Tipo.PAGO, pago, bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado.CONFIRMADA, confirma);
        assertThat(revertidos("PAGO_PROVEEDOR")).isEqualTo(pagos);

        anular(Tipo.FACTURA, factura);
        enlazar("FACTURA_PROVEEDOR", factura, "ANULACION");
        assertThat(revertidos("FACTURA_PROVEEDOR"))
                .as("anulada por el camino normal")
                .isEqualTo(facturas);
    }
}
