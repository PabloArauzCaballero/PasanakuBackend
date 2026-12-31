package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-21 / R-BIL-66 · una sola orden de cobro viva por cuota, y se cierra junto con lo que la deja sin sentido. */
class CU21CuotaPorQrUnaVivaTest extends BaseDeCuotaPorQr {

    private static final String VIVAS =
            "SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ? AND estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')";

    @Autowired
    private CU21PagarConSaldo conSaldo;

    private void pagarConSaldo(UUID cuota, boolean periodoAbierto) {
        var ctx = ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        conSaldo.pagarConSaldo(UUID.randomUUID().toString(), cuota, Optional.empty(), periodoAbierto, ctx);
    }

    private String estadoDeLaOrden(Http orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.orden_cobro WHERE id = ?::uuid", orden.texto("ordenCobroId"))
                .get(0, String.class);
    }

    private void cambiar(String sentencia) {
        dslFixtura.execute(sentencia, obligacion);
    }

    @Test
    @DisplayName(
            "Dado una cuota con su orden viva · Cuando se intenta insertar una segunda orden viva · Entonces la base la rechaza")
    void laBaseImpideDos() {
        pedir(UUID.randomUUID());

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica, estado,
    emitida_en, expira_en, clave_idempotencia)
SELECT gen_random_uuid(), obligacion_id, proveedor_id, monto_exacto, moneda, 'segunda-viva', 'ENTREGADA', now(),
       now() + interval '1 hour', 'otra' FROM aportes.orden_cobro WHERE obligacion_id = ?""",
                        obligacion))
                .hasMessageContaining("uq_orden_cobro_viva");
        assertThat(contar(VIVAS, obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una orden viva · Cuando la persona paga con saldo · Entonces la orden queda ANULADA junto con el pago en proceso")
    void elSaldoLaCierra() {
        Http orden = pedir(UUID.randomUUID());

        pagarConSaldo(obligacion, true);

        assertThat(estadoDeLaOrden(orden)).isEqualTo("ANULADA");
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado una orden viva · Cuando el pago con saldo se rechaza · Entonces la orden sigue viva")
    void elSaldoRechazadoNoLaToca() {
        Http orden = pedir(UUID.randomUUID());

        assertThatThrownBy(() -> pagarConSaldo(obligacion, false)).hasMessageContaining("periodo");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("GENERADA");
    }

    @Test
    @DisplayName(
            "Dado una orden viva · Cuando cambia lo que falta o la cuota deja de cobrarse · Entonces la orden se cierra")
    void cambiaElPendiente() {
        for (String cambio : List.of(
                "UPDATE aportes.obligacion_aporte SET monto_recargo = 5.00 WHERE id = ?",
                "UPDATE aportes.obligacion_aporte SET monto_condonado = 10.00 WHERE id = ?",
                "UPDATE aportes.obligacion_aporte SET monto_cubierto_garantia = 10.00 WHERE id = ?",
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 10.00, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                "UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?",
                "UPDATE aportes.obligacion_aporte SET estado = 'CUBIERTO_POR_GARANTIA' WHERE id = ?")) {
            cambiar(
                    "UPDATE aportes.obligacion_aporte SET estado = 'PENDIENTE', monto_recargo = 0, monto_condonado = 0, monto_cubierto_garantia = 0, monto_pagado = 0 WHERE id = ?");
            Http orden = pedir(UUID.randomUUID());
            assertThat(contar(VIVAS, obligacion)).as(cambio).isEqualTo(1);

            cambiar(cambio);

            assertThat(estadoDeLaOrden(orden)).as(cambio).isEqualTo("ANULADA");
        }
    }

    @Test
    @DisplayName(
            "Dado una orden viva · Cuando la cuota pasa a mora sin cambiar lo que falta · Entonces la orden sigue viva")
    void laMoraSolaNoLaCierra() {
        Http orden = pedir(UUID.randomUUID());

        cambiar("UPDATE aportes.obligacion_aporte SET estado = 'EN_MORA' WHERE id = ?");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("GENERADA");
    }

    @Test
    @DisplayName(
            "Dado una orden vencida que nadie marco · Cuando se emite otra · Entonces la vieja queda EXPIRADA y hay una sola viva")
    void vencidaSinMarcar() {
        Http primera = pedir(UUID.randomUUID());
        dslFixtura.execute(
                "UPDATE aportes.orden_cobro SET emitida_en = now() - interval '2 hours', expira_en = now() - interval '1 hour' WHERE obligacion_id = ?",
                obligacion);

        exigir(pedir(UUID.randomUUID()), 201);

        assertThat(estadoDeLaOrden(primera)).isEqualTo("EXPIRADA");
        assertThat(contar(VIVAS, obligacion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una cuota pendiente · Cuando llegan a la vez el pago con saldo y el pedido del QR veinte veces · Entonces nunca queda un pago en proceso con un QR vivo")
    void saldoYQrALaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int vuelta = 0; vuelta < 20; vuelta++) {
                obligacion = fixtura.obligacion(persona, "100.00", 10).id();
                UUID cuota = obligacion;
                var largada = new CyclicBarrier(2);
                var qr = hilos.submit(() -> {
                    largada.await();
                    return pedir(UUID.randomUUID());
                });
                var saldo = hilos.submit(() -> {
                    largada.await();
                    pagarConSaldo(cuota, true);
                    return true;
                });
                saldo.get();
                Http r = qr.get();

                assertThat(r.estado()).as(r.json().toString()).isIn(201, 422);
                assertThat(contar(VIVAS, cuota)).isZero();
                assertThat(pagos()).isEqualTo(1);
            }
        }
    }
}
