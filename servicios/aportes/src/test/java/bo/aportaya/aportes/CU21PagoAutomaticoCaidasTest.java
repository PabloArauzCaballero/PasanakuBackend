package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.FixturaDeAportes.Obligacion;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.AporteAplicado;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.Resultado;
import bo.aportaya.aportes.aplicacion.MoraPorVencimiento;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El pago automatico cuando algo se cruza o se cae: la cuota se paga una vez, entera, o queda como estaba. */
class CU21PagoAutomaticoCaidasTest extends BaseDePagoAutomatico {

    @Test
    @DisplayName(
            "concurrencia · la persona paga a mano mientras corre el automático: un solo pago y un solo pedido de débito")
    void aManoYAutomaticoALaVez() {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            UUID persona = fixtura.usuario();
            var o = encendida(persona, 0);
            var largada = new CountDownLatch(1);
            var aMano = CompletableFuture.supplyAsync(() -> {
                try {
                    largada.await();
                    pagarAMano(o, persona);
                    return 1;
                } catch (ErrorDeNegocio yaHayUno) {
                    assertThat(yaHayUno.codigo()).isEqualTo(CodigoError.de(21, 18));
                    return 0;
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            });
            grupos.mientras = largada::countDown;

            var r = correr();

            assertThat(r.pedidas() + aMano.join()).as("gana uno solo").isEqualTo(1);
            assertThat(r.fallidas())
                    .as("que ya se este pagando no es una falla")
                    .isZero();
            assertThat(pagos(o.id())).isEqualTo(1);
            assertThat(pedidos(o)).isEqualTo(1);
            debito(o.id(), elPago(o.id()), true);
            assertThat(cuota(o.id())).isEqualTo("PAGADO");
        }
    }

    @Test
    @DisplayName(
            "rechaza · la persona ya pagó a mano cuando le toca al automático, con el débito hecho o en camino: no se pide otro")
    void pagoAManoAntes() {
        for (boolean debitado : new boolean[] {true, false}) {
            UUID persona = fixtura.usuario();
            var o = encendida(persona, 0);
            grupos.mientras = () -> {
                pagarAMano(o, persona);
                if (debitado) {
                    debito(o.id(), elPago(o.id()), true);
                }
            };

            var r = correr();
            grupos.mientras = () -> {};

            assertThat(r.pedidas()).isZero();
            assertThat(r.fallidas()).isZero();
            assertThat(r.noCorresponde()).isEqualTo(1);
            assertThat(pedidos(o)).isEqualTo(1);
            debito(o.id(), elPago(o.id()), true);
            assertThat(pagado(o)).isEqualByComparingTo("100.00");
        }
    }

    @Test
    @DisplayName(
            "cuadre · límite · de una cuota pagada en parte se pide lo que falta; si no alcanza, lo ya pagado queda igual")
    void loQueFalta() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO_PARCIAL', monto_pagado = 60 WHERE id = ?",
                o.id());

        correr();
        var pedido = pedidoDeDebito(o.id());
        assertThat(pedido.get("monto")).isEqualTo("40.00");
        debito(o.id(), elPago(o.id()), false);
        assertThat(cuota(o.id())).isEqualTo("PAGADO_PARCIAL");
        assertThat(pagado(o)).as("todo o nada").isEqualByComparingTo("60.00");

        enElDia(1);
        assertThat(correr().pedidas()).isEqualTo(1);
        debito(o.id(), elPago(o.id()), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
        assertThat(pagado(o)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "reintento · se debitó y el servicio cae antes de dar la cuota por pagada: no se pide otro débito ni pasa a mora, y al volver queda pagada una sola vez")
    void caeEntreElDebitoYLaCuota() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        assertThat(correr().pedidas()).isEqualTo(1);
        var aviso = new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), elPago(o.id()), o.id());

        assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                    assertThat(confirmar(aviso)).isEqualTo(Resultado.CONFIRMADO);
                    throw new IllegalStateException("se cayo antes de confirmar la transaccion");
                }))
                .hasMessageContaining("se cayo");

        assertThat(cuota(o.id())).as("no quedo a medias").isEqualTo("PENDIENTE");
        assertThat(pagado(o)).isZero();
        for (int dia = 0; dia <= 3; dia++) {
            enElDia(dia);
            assertThat(correr().pedidas()).as("dia " + dia).isZero();
        }
        enElDia(4);
        correrLaMora();
        assertThat(cuota(o.id())).as("con el debito en camino no hay mora").isEqualTo("PENDIENTE");
        assertThat(pedidos(o)).isEqualTo(1);

        assertThat(transaccion.<Resultado>execute(t -> confirmar(aviso))).isEqualTo(Resultado.CONFIRMADO);
        assertThat(transaccion.<Resultado>execute(t -> confirmar(aviso))).isEqualTo(Resultado.DUPLICADO);
        var otraVez = new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), aviso.pagoId(), o.id());
        assertThat(transaccion.<Resultado>execute(t -> confirmar(otraVez))).isEqualTo(Resultado.YA_CONFIRMADO);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
        assertThat(pagado(o)).isEqualByComparingTo("100.00");
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · el mismo débito avisado dos veces a la vez: la cuota se paga una sola vez")
    void elMismoDebitoALaVez() {
        var o = encendida(fixtura.usuario(), 0);
        correr();
        var pago = elPago(o.id());
        var resultado = new AtomicReference<Resultado>();
        var otro = CompletableFuture.runAsync(() -> resultado.set(transaccion.execute(
                t -> confirmar(new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), pago, o.id())))));
        Resultado este = transaccion.execute(
                t -> confirmar(new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), pago, o.id())));
        otro.join();

        assertThat(new Resultado[] {este, resultado.get()})
                .containsExactlyInAnyOrder(Resultado.CONFIRMADO, Resultado.YA_CONFIRMADO);
        assertThat(pagado(o)).isEqualByComparingTo("100.00");
    }

    private Resultado confirmar(AporteAplicado aviso) {
        CU21ConfirmarAporte cu = CobroConDebitoInmediato.confirmacion(
                new Datos(dsl),
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                new Outbox("aportes"),
                BaseDeCalendario.mora(reloj),
                reloj);
        return cu.procesar(aviso);
    }

    private void correrLaMora() {
        transaccion.executeWithoutResult(
                t -> new MoraPorVencimiento(new Datos(dsl), BaseDeCalendario.mora(reloj)).correr(delProceso()));
    }

    private static ContextoSesion delProceso() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private int pedidos(Obligacion o) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                o.id());
    }

    private BigDecimal pagado(Obligacion o) {
        return dslFixtura
                .fetchOne("SELECT monto_pagado FROM aportes.obligacion_aporte WHERE id = ?", o.id())
                .get(0, BigDecimal.class);
    }
}
