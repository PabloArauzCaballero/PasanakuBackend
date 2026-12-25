package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S3.M3 · subrogacion: lo que paga el moroso se imputa primero a la deuda con el fondo. Datos SINTETICOS. */
class CUSubrogacionTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "subrogacion · lo que paga el moroso se imputa primero a la deuda con el fondo; el excedente va a la cuota; el mismo pago dos veces no abona dos veces")
    void imputacionDelPago() {
        var c = caso("1000.00");
        cubrir(cuota(c, "500.00", 1));
        UUID pago = pago(c, "200.00");
        var rec = recuperacion();

        // Correcto/limite: pago 200 menor que la deuda 500 → todo a la deuda, nada a la cuota.
        var r1 = transaccion.execute(
                t -> rec.imputar(c.participante(), pago, Dinero.de("200.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r1.aplicadoALaDeuda()).isEqualTo(Dinero.de("200.00", Moneda.BOB));
        assertThat(r1.aLaCuota().esCero()).isTrue();
        assertThat(saldo(c)).isEqualByComparingTo("700.00");
        // Idempotencia: el mismo pago otra vez no abona nada.
        var otra = transaccion.execute(
                t -> rec.imputar(c.participante(), pago, Dinero.de("200.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(otra.duplicado()).isTrue();
        assertThat(otra.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(saldo(c)).isEqualByComparingTo("700.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ?",
                        c.registro()))
                .isEqualTo(1);
        // F1.L5 (D24): el pago de la deuda viaja con su asiento (origen COBRO_CXC, id = el pago), UNA vez por pago.
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.deuda_abonada' AND payload->'asiento'->>'origenTipo' = 'COBRO_CXC' AND payload->'asiento'->>'origenId' = ? AND jsonb_array_length(payload->'asiento'->'partidas') = 2",
                        pago.toString()))
                .isEqualTo(1);

        // Limite: pago mayor que lo que queda (300): paga la deuda entera y el excedente 50 va a la cuota.
        var r2 = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "350.00"), Dinero.de("350.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r2.aplicadoALaDeuda()).isEqualTo(Dinero.de("300.00", Moneda.BOB));
        assertThat(r2.aLaCuota()).isEqualTo(Dinero.de("50.00", Moneda.BOB));
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ? AND estado = 'PAGADA' AND saldo_actual = 0",
                        c.registro()))
                .isEqualTo(1);
        assertThat(deudaViva(c).esCero()).isTrue();

        // Sin deuda viva: todo el pago va a la cuota (nunca queda dinero sin aplicar).
        var r3 = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "80.00"), Dinero.de("80.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r3.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(r3.aLaCuota()).isEqualTo(Dinero.de("80.00", Moneda.BOB));
    }

    @Test
    @DisplayName(
            "recargo · el fondo recupera solo el capital: pagando 500.00 + 6.25 de recargo el fondo sube 500.00, el recargo no es suyo, y repetir el pago del recargo no abona dos veces")
    void elRecargoNoEsDelFondo() {
        var c = caso("1000.00");
        cubrir(cuota(c, "500.00", 1));
        dslFixtura.execute(
                "UPDATE garantia.deuda_participante SET recargos_acumulados = 6.25, saldo_actual = saldo_actual + 6.25 WHERE registro_id = ?",
                c.registro());
        var rec = recuperacion();

        var capital = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "500.00"), Dinero.de("500.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(capital.aplicadoALaDeuda()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");

        UUID pagoRecargo = pago(c, "10.00");
        var recargo = transaccion.execute(
                t -> rec.imputar(c.participante(), pagoRecargo, Dinero.de("10.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(recargo.aplicadoALaDeuda()).isEqualTo(Dinero.de("6.25", Moneda.BOB));
        assertThat(recargo.aLaCuota()).isEqualTo(Dinero.de("3.75", Moneda.BOB));
        // El fondo no recibe el recargo: sigue en 1000.00.
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ? AND a.aplicado_a_recargos = 6.25 AND a.aplicado_a_capital = 0",
                        c.registro()))
                .isEqualTo(1);
        // El mismo pago otra vez: duplicado, nada se abona.
        var otra = transaccion.execute(
                t -> rec.imputar(c.participante(), pagoRecargo, Dinero.de("10.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(otra.duplicado() || otra.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ?",
                        c.registro()))
                .isEqualTo(2);
    }
}
