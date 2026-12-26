package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-04 y R-CTB-06 · escribiendo directo con el rol del servicio: el tope del saldo lo pone la base, no el caso de uso. */
class CU103SaldoEnLaBaseTest extends EscenarioDeAnulacion {

    private UUID facturaDeCien() {
        return aprobada(factura("100.00", enPeriodo(2))).facturaId();
    }

    private UUID cuentaDeCien() {
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta("OTRO", UUID.randomUUID(), null, new BigDecimal("100.00"), "BOB", enPeriodo(2)),
                cargador));
    }

    /** El motivo del rechazo, o vacio si entro. {@code transaccion} ya entra como {@code svc_erp}. */
    private String pagarDirecto(UUID factura, String monto) {
        return escribir(
                """
                INSERT INTO erp.pago_a_proveedor
                    (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por,
                     clave_idempotencia)
                VALUES (?, ?::numeric, 'BOB', 'TRANSFERENCIA', ?, now(), ?, gen_random_uuid())
                """,
                factura,
                monto,
                comprobante(),
                tesoreria.usuarioId());
    }

    private String cobrarDirecto(UUID cuenta, String monto, String moneda) {
        return escribir(
                """
                INSERT INTO erp.cobro_cuenta_por_cobrar
                    (cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro, registrado_por, clave_idempotencia)
                VALUES (?, ?::numeric, ?, now(), 'QR', ?, gen_random_uuid())
                """,
                cuenta,
                monto,
                moneda,
                tesoreria.usuarioId());
    }

    private String escribir(String sql, Object... parametros) {
        try {
            transaccion.executeWithoutResult(t -> {
                assertThat(dsl.fetchValue("SELECT current_user::text")).isEqualTo("svc_erp");
                dsl.execute(sql, parametros);
            });
            return "";
        } catch (org.springframework.dao.DataAccessException | org.jooq.exception.DataAccessException e) {
            return raizDe(e);
        }
    }

    private static String saldado(String tipo, UUID id) {
        return dslFixtura
                .fetchOne("SELECT erp.fn_ctb_saldado(?, ?)", tipo, id)
                .get(0, BigDecimal.class)
                .toPlainString();
    }

    @Test
    @DisplayName("rechaza por R-CTB-04: por fuera del servicio, la base no deja pagar mas que el saldo")
    void pagoDeMas() {
        UUID factura = facturaDeCien();

        assertThat(pagarDirecto(factura, "100.01")).contains("R-CTB-04");
        assertThat(pagarDirecto(factura, "60.00")).isEmpty();
        assertThat(pagarDirecto(factura, "40.01")).contains("R-CTB-04");
        assertThat(pagarDirecto(factura, "40.00")).isEmpty();
        assertThat(pagarDirecto(factura, "0.01")).contains("R-CTB-04");
        assertThat(saldado("FACTURA", factura)).isEqualTo("100.00");
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-06: por fuera del servicio, la base no deja cobrar mas que el saldo ni en otra moneda")
    void cobroDeMas() {
        UUID cuenta = cuentaDeCien();

        assertThat(cobrarDirecto(cuenta, "10.00", "USD")).contains("R-CTB-06").contains("USD");
        assertThat(cobrarDirecto(cuenta, "100.01", "BOB")).contains("R-CTB-06");
        assertThat(cobrarDirecto(cuenta, "99.99", "BOB")).isEmpty();
        assertThat(cobrarDirecto(cuenta, "0.02", "BOB")).contains("R-CTB-06");
        assertThat(cobrarDirecto(cuenta, "0.01", "BOB")).isEmpty();
        assertThat(saldado("CUENTA_POR_COBRAR", cuenta)).isEqualTo("100.00");
    }

    @Test
    @DisplayName("rechaza por R-CTB-04: un pago con la anulacion pedida sigue contando; confirmada, deja de contar")
    void elPagoAnuladoLiberaElSaldo() {
        UUID factura = facturaDeCien();
        assertThat(pagarDirecto(factura, "100.00")).isEmpty();
        UUID pago = pagoDe(factura);

        pedir(Tipo.PAGO, pago, pide);
        assertThat(pagarDirecto(factura, "1.00")).contains("R-CTB-04");
        resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma);

        assertThat(pagarDirecto(factura, "100.01")).contains("R-CTB-04");
        assertThat(pagarDirecto(factura, "100.00")).isEmpty();
    }

    @Test
    @DisplayName("rechaza por R-CTB-06: un cobro cuenta hasta que se anula, y anulado deja de contar")
    void elCobroAnuladoLiberaElSaldo() {
        UUID cuenta = cuentaDeCien();
        var cobro = transaccion.execute(t ->
                cobroCU.cobrar(new EntradaCobro(cuenta, new BigDecimal("100.00"), "QR", UUID.randomUUID()), tesoreria));
        assertThat(cobrarDirecto(cuenta, "0.01", "BOB")).contains("R-CTB-06");

        anular(Tipo.COBRO, cobro.cobroId());

        assertThat(cobrarDirecto(cuenta, "100.01", "BOB")).contains("R-CTB-06");
        assertThat(cobrarDirecto(cuenta, "100.00", "BOB")).isEmpty();
    }

    @Test
    @DisplayName("concurrencia: dos escrituras directas a la vez que juntas superan el saldo, entra una sola (x10)")
    void dosALaVez() {
        for (int i = 0; i < 10; i++) {
            unaVuelta();
        }
    }

    private void unaVuelta() {
        UUID factura = facturaDeCien();
        UUID cuenta = cuentaDeCien();
        var barrera = new CyclicBarrier(4);

        var pagos = List.of(
                aLaVez(barrera, () -> pagarDirecto(factura, "70.00")),
                aLaVez(barrera, () -> pagarDirecto(factura, "70.00")));
        var cobros = List.of(
                aLaVez(barrera, () -> cobrarDirecto(cuenta, "70.00", "BOB")),
                aLaVez(barrera, () -> cobrarDirecto(cuenta, "70.00", "BOB")));

        assertThat(pagos.stream().map(CompletableFuture::join))
                .containsOnlyOnce("")
                .anyMatch(m -> m.contains("R-CTB-04"));
        assertThat(cobros.stream().map(CompletableFuture::join))
                .containsOnlyOnce("")
                .anyMatch(m -> m.contains("R-CTB-06"));
        assertThat(saldado("FACTURA", factura)).isEqualTo("70.00");
        assertThat(saldado("CUENTA_POR_COBRAR", cuenta)).isEqualTo("70.00");
    }

    private static CompletableFuture<String> aLaVez(CyclicBarrier barrera, java.util.function.Supplier<String> accion) {
        return CompletableFuture.supplyAsync(
                () -> {
                    try {
                        barrera.await(30, java.util.concurrent.TimeUnit.SECONDS);
                        return accion.get();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                },
                Thread::startVirtualThread);
    }
}
