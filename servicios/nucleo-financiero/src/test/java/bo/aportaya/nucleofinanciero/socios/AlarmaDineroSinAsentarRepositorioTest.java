package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeDevolucionDelFondo;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ALR-11 sobre la base real y con el rol que la consulta ({@code rol_alarmas}). Se mide por diferencia: otras pruebas dejan
 * eventos en las bandejas.
 */
class AlarmaDineroSinAsentarRepositorioTest extends BaseDeMayorDelSocio {

    @Test
    @DisplayName("una devolucion del fondo asentada cuenta mientras la plata no llegue a las billeteras")
    void laDevolucionTieneDosPasos() {
        int asiento = sinAplicar("garantia.fondo_devuelto", ConsumoDeAsientos.CONSUMIDOR);
        int billeteras = sinAplicar("garantia.fondo_devuelto", ConsumoDeDevolucionDelFondo.CONSUMIDOR);
        UUID evento = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO garantia.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id)
                VALUES (?, 'garantia.fondo_devuelto', 'fondo_garantia', ?, '{"asiento":{"partidas":[{}]}}'::jsonb, ?)
                """,
                evento,
                UUID.randomUUID(),
                UUID.randomUUID());
        try {
            marcar(evento, ConsumoDeAsientos.CONSUMIDOR);
            assertThat(sinAplicar("garantia.fondo_devuelto", ConsumoDeAsientos.CONSUMIDOR))
                    .isEqualTo(asiento);
            assertThat(sinAplicar("garantia.fondo_devuelto", ConsumoDeDevolucionDelFondo.CONSUMIDOR))
                    .isEqualTo(billeteras + 1);

            marcar(evento, ConsumoDeDevolucionDelFondo.CONSUMIDOR);
            assertThat(sinAplicar("garantia.fondo_devuelto", ConsumoDeDevolucionDelFondo.CONSUMIDOR))
                    .isEqualTo(billeteras);
        } finally {
            dslFixtura.execute("DELETE FROM garantia.evento_dominio WHERE id = ?", evento);
        }
    }

    @Test
    @DisplayName("el reparto de un grupo que termino cuenta hasta que se procesa")
    void elRepartoDelCierre() {
        int antes = sinAplicar("grupos.reparto_del_cierre", CU215RepartirAlCierre.CONSUMIDOR);
        UUID evento = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id)
                VALUES (?, 'grupos.reparto_del_cierre', 'grupo', ?, '{}'::jsonb, ?)
                """,
                evento,
                UUID.randomUUID(),
                UUID.randomUUID());
        try {
            assertThat(sinAplicar("grupos.reparto_del_cierre", CU215RepartirAlCierre.CONSUMIDOR))
                    .isEqualTo(antes + 1);
            marcar(evento, CU215RepartirAlCierre.CONSUMIDOR);
            assertThat(sinAplicar("grupos.reparto_del_cierre", CU215RepartirAlCierre.CONSUMIDOR))
                    .isEqualTo(antes);
        } finally {
            dslFixtura.execute("DELETE FROM grupos.evento_dominio WHERE id = ?", evento);
        }
    }

    @Test
    @DisplayName("una venta y un retiro reales de un negocio cuentan hasta que el libro los asienta")
    void laVentaYElRetiroDeUnNegocio() {
        int ventas = delSocio(AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO);
        int retiros = delSocio(AsentarEnElMayorLoDelSocio.RETIRO_PAGADO);
        UUID persona = usuario();
        UUID venta = ventaLiberada(persona, billetera(persona, "500.00"), socio, "120.00");
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        EnCaminoAlBanco.dejar(dslFixtura, orden);
        UUID retiro =
                transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema)).transaccionId();
        assertThat(delSocio(AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO)).isEqualTo(ventas + 1);
        assertThat(delSocio(AsentarEnElMayorLoDelSocio.RETIRO_PAGADO)).isEqualTo(retiros + 1);

        asentar(AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO, venta);
        asentar(AsentarEnElMayorLoDelSocio.RETIRO_PAGADO, retiro);
        assertThat(delSocio(AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO)).isEqualTo(ventas);
        assertThat(delSocio(AsentarEnElMayorLoDelSocio.RETIRO_PAGADO)).isEqualTo(retiros);
    }

    /** Con el identificador que el evento tiene en la bandeja: es el que viaja por Kafka y el que queda en la marca. */
    private void asentar(String tipo, UUID transaccionId) {
        UUID evento = dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND payload->>'transaccionId' = ?",
                        tipo,
                        transaccionId.toString())
                .get(0, UUID.class);
        consumir(evento, tipo, eventoDeBandeja(tipo, "transaccionId", transaccionId));
    }

    private int delSocio(String tipo) {
        return sinAplicar(tipo, AsentarEnElMayorLoDelSocio.CONSUMIDOR);
    }

    private void marcar(UUID evento, String consumidor) {
        dslFixtura.execute(
                "INSERT INTO nucleo_financiero.evento_consumido (id_evento, consumidor) VALUES (?, ?)",
                evento,
                consumidor);
    }

    private int sinAplicar(String tipo, String consumidor) {
        return dslFixtura.transactionResult(c -> {
            c.dsl().execute("SET LOCAL ROLE rol_alarmas");
            return c.dsl()
                    .fetchOne(
                            """
                            SELECT coalesce(sum(cuantos), 0)::int FROM aportes.fn_ops_pedidos_de_dinero_sin_aplicar(0)
                             WHERE tipo = ? AND consumidor = ?
                            """,
                            tipo,
                            consumidor)
                    .get(0, Integer.class);
        });
    }
}
