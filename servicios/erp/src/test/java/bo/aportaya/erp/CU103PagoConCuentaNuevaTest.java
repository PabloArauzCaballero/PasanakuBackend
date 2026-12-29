package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · pagarle a un proveedor que cambio su cuenta: la espera y quien autoriza (R-CTB-60). */
class CU103PagoConCuentaNuevaTest extends EscenarioDeCuentaDeProveedor {

    /** Vuelve a cargar un pago anulado porque se cargo mal: su plata salio. */
    private EntradaPago correccion(UUID factura, UUID anulado, String monto) {
        String comprobante = dslFixtura
                .fetchOne("SELECT numero_comprobante FROM erp.pago_a_proveedor WHERE id = ?", anulado)
                .get(0, String.class);
        return new EntradaPago(
                factura, new BigDecimal(monto), "BOB", "TRANSFERENCIA", comprobante, UUID.randomUUID(), true);
    }

    private UUID pagoMalCargado(UUID factura) {
        pagar(pago(factura, "40.00"));
        UUID pagoId = pagoDe(factura);
        anularMalCargado(pagoId);
        return pagoId;
    }

    private void anularMalCargado(UUID pagoId) {
        transaccion.execute(t -> cu210.pedir(
                new EntradaAnulacion(
                        Tipo.PAGO, pagoId, "Importe mal", Optional.of(Caso.DATO_EQUIVOCADO), Optional.empty()),
                pide));
        resolver(Tipo.PAGO, pagoId, Resultado.CONFIRMADA, confirma);
    }

    /** El mismo pago escrito derecho en la base, sin pasar por el servicio. */
    private String derechoEnLaBase(EntradaPago pago, UUID reemplazaA, UUID autoriza) {
        return rechazaLaBase(
                """
                INSERT INTO erp.pago_a_proveedor (id, factura_proveedor_id, monto, moneda, fecha_pago, forma_pago,
                       numero_comprobante, autorizado_por, clave_idempotencia, reemplaza_a)
                VALUES (gen_random_uuid(), ?, ?, 'BOB', now(), 'TRANSFERENCIA', ?, ?, gen_random_uuid(), ?)
                """,
                pago.facturaId(),
                pago.monto(),
                pago.numeroComprobante(),
                autoriza,
                reemplazaA);
    }

    @Test
    @DisplayName(
            "Dada una cuenta confirmada que todavía espera · Cuando Tesorería paga al proveedor · Entonces el sistema"
                    + " devuelve PROVEEDOR_EN_ESPERA y no queda pago; cumplida la espera, se paga")
    void espera() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        UUID cuenta = proponer(NUMERO, cargador);
        assertThat(pagar(pago(factura, "10.00"))).as("una propuesta no frena").isEqualTo("PAGADA_PARCIAL");
        responder(cuenta, true, confirma);

        rechazaCon("AP-CU103-17", () -> pagar(pago(factura, "20.00")));
        assertThat(contar("SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?", factura))
                .isEqualTo(1);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor (id, factura_proveedor_id, monto, moneda, fecha_pago, forma_pago,
                               numero_comprobante, autorizado_por, clave_idempotencia)
                        VALUES (gen_random_uuid(), ?, 20, 'BOB', now(), 'TRANSFERENCIA', 'TRF-SIN-ESPERA', ?, gen_random_uuid())
                        """,
                        factura,
                        tesoreria.usuarioId()))
                .contains("R-CTB-60");

        pasoLaEspera(cuenta);
        assertThat(pagar(pago(factura, "90.00"))).isEqualTo("PAGADA");
        assertThat(lista(tesoreria).get(0).estado()).isEqualTo("VIGENTE");
        assertThat(cuentasUsadas(factura)).containsExactly(null, cuenta);
    }

    /** A que cuenta salio cada pago de la factura, en orden. */
    private List<UUID> cuentasUsadas(UUID factura) {
        return dslFixtura
                .fetch(
                        """
                        SELECT cuenta_de_proveedor_id FROM erp.pago_a_proveedor
                         WHERE factura_proveedor_id = ? ORDER BY fecha_pago, id
                        """,
                        factura)
                .map(f -> f.get(0, UUID.class));
    }

    @Test
    @DisplayName("Dado un pago transferido a la cuenta de antes y vuelto a cargar tras cambiarla · Cuando se guarda ·"
            + " Entonces dice la cuenta a la que salió la plata, no la vigente hoy; un cheque no dice ninguna")
    void cuentaUsada() {
        UUID vieja = proponer(NUMERO, cargador);
        responder(vieja, true, aprobador);
        pasoLaEspera(vieja);
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        UUID anulado = pagoMalCargado(factura);
        UUID nueva = proponer("33334444", cargador);
        responder(nueva, true, aprobador);
        assertThat(pagar(correccion(factura, anulado, "40.00"))).isEqualTo("PAGADA_PARCIAL");
        assertThat(cuentasUsadas(factura)).containsExactly(vieja, vieja);
        pasoLaEspera(nueva);
        pagar(pago(factura, "10.00"));
        var cheque = new EntradaPago(factura, new BigDecimal("5.00"), "BOB", "CHEQUE", "CHQ-1", UUID.randomUUID());
        pagar(cheque);
        assertThat(cuentasUsadas(factura)).containsExactly(vieja, vieja, nueva, null);
    }

    @Test
    @DisplayName("compensa: volver a cargar un pago anterior al cambio de cuenta no espera, hasta su mismo importe")
    void pagoCorregido() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        UUID anulado = pagoMalCargado(factura);
        responder(proponer(NUMERO, cargador), true, aprobador);

        var deMas = correccion(factura, anulado, "40.01");
        rechazaCon("AP-CU103-17", () -> pagar(deMas));
        assertThat(derechoEnLaBase(deMas, anulado, tesoreria.usuarioId())).contains("R-CTB-60");
        assertThat(pagar(correccion(factura, anulado, "40.00"))).isEqualTo("PAGADA_PARCIAL");
        rechazaCon("AP-CU103-17", () -> pagar(pago(factura, "5.00")));
    }

    @Test
    @DisplayName("rechaza por R-CTB-60 volver a cargar, durante la espera, un pago posterior al cambio de cuenta")
    void pagoPosteriorAlCambio() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        UUID anulado = pagoMalCargado(factura);
        responder(proponer(NUMERO, cargador), true, aprobador);
        // Como si se hubiera pagado despues de confirmar la cuenta nueva.
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    "UPDATE erp.pago_a_proveedor SET fecha_pago = clock_timestamp() + interval '1 second' WHERE id = ?",
                    anulado);
        });

        var otraVez = correccion(factura, anulado, "40.00");
        rechazaCon("AP-CU103-17", () -> pagar(otraVez));
        assertThat(derechoEnLaBase(otraVez, anulado, tesoreria.usuarioId())).contains("R-CTB-60");
    }

    @Test
    @DisplayName(
            "Dada una cuenta vigente · Cuando quiere pagar quien la propuso o quien la confirmó · Entonces el sistema devuelve"
                    + " MISMO_APROBADOR_Y_PAGADOR; otra persona paga")
    void quienTocoLaCuentaNoPaga() {
        UUID factura = aprobada(factura("100.00", enPeriodo(3))).facturaId();
        var propone = contextoDe(fixtura.usuario());
        UUID cuenta = proponer(NUMERO, propone);
        responder(cuenta, true, confirma);
        pasoLaEspera(cuenta);
        for (var quien : List.of(propone, confirma)) {
            var pago = pago(factura, "10.00");
            rechazaCon("AP-CU103-02", () -> transaccion.execute(t -> facturaCU.pagar(pago, quien)));
            assertThat(derechoEnLaBase(pago, null, quien.usuarioId())).contains("R-CTB-60");
        }
        assertThat(pagar(pago(factura, "100.00"))).isEqualTo("PAGADA");
    }
}
