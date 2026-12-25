package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.ComisionDePasanaku;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S8.M3 · la comision en la orden: concurrencia, cobro unico e invalidos (segunda parte de {@link CU21ComisionEnLaOrdenTest}). */
class CU21ComisionEnLaOrdenInvalidosTest extends BaseDeComisionEnLaOrden {

    @Test
    @DisplayName(
            "reintento · límite: dos emisiones simultaneas con la misma clave dejan UNA orden y la misma respuesta")
    void emisionConcurrente() throws Exception {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);
        Callable<Orden> emitir =
                () -> emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-7", "k-c-7"), pagador);

        var pool = Executors.newFixedThreadPool(2);
        try {
            var f1 = pool.submit(emitir);
            var f2 = pool.submit(emitir);
            assertThat(f1.get().id()).isEqualTo(f2.get().id());
        } finally {
            pool.shutdownNow();
        }
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · límite (idempotencia del cobro): el mismo aviso del proveedor dos veces y otro evento sobre la orden ya pagada = UN pago y UN aviso de comision")
    void cobroUnaSolaVez() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = emitir(
                ComisionDoble.conPorcentaje("2.50", T0),
                entrada(ob.id(), prov, pagador, "500.00", "ref-c-8", "k-c-8"),
                pagador);
        Instant ahora = T0.plusSeconds(30);

        var a = webhook("e-c-8", "ref-c-8", "512.50", ahora);
        var b = webhook("e-c-8", "ref-c-8", "512.50", ahora);
        var c = webhook("e-c-8b", "ref-c-8", "512.50", ahora);

        assertThat(a.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(b.estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(c.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento · límite: si tarifas esta cotizando el otro toque, se espera y se devuelve la orden del primero; si nunca termina, AP-CU21-12")
    void otroToqueCotizando() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var pedido = entrada(ob.id(), prov, pagador, "500.00", "ref-c-20", "k-c-20");
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);
        var preguntas = new AtomicInteger();
        ComisionDePasanaku ocupada = p -> {
            if (preguntas.incrementAndGet() == 2) {
                emitir(tarifas, pedido, pagador); // el primer toque termina mientras este espera
            }
            throw new ComisionDePasanaku.CotizacionEnProceso();
        };

        var orden = new CU21EmitirOrdenDeCobro(
                        new Datos(dsl), gestor, ordenes, Reloj.fijo(T0), new ObligacionRepositorio(), ocupada)
                .emitir(pedido, contextoDe(pagador));

        assertThat(orden.monto()).isEqualByComparingTo("512.50");
        assertThat(preguntas).as("la tercera vez ya encuentra la orden").hasValue(2);
        assertThat(tarifas.pedidos).hasSize(1);

        var otro = entrada(ob.id(), prov, pagador, "500.00", "ref-c-21", "k-c-21");
        preguntas.set(100);
        assertThatThrownBy(() -> new CU21EmitirOrdenDeCobro(
                                new Datos(dsl), gestor, ordenes, Reloj.fijo(T0), new ObligacionRepositorio(), ocupada)
                        .emitir(otro, contextoDe(pagador)))
                .hasMessageContaining("intentalo de nuevo");
        assertThat(preguntas).as("no insiste para siempre").hasValue(105);
    }

    // ----------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "rechaza · inválido: tarifas caido -> AP-CU21-12 y NO hay orden (ni se inventa ni se omite la comision)")
    void sinTarifasNoSeEmite() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        assertThatThrownBy(() -> emitir(
                        ComisionDoble.caida(), entrada(ob.id(), prov, pagador, "500.00", "ref-c-9", "k-c-9"), pagador))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("comision");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · inválido: cotizacion ya vencida al emitir, o en otra moneda que la cuota -> AP-CU21-12 sin orden")
    void cotizacionInservible() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        assertThatThrownBy(() -> emitir(
                        ComisionDoble.conPorcentaje("2.50", T0).conVigencia(Duration.ZERO),
                        entrada(ob.id(), prov, pagador, "500.00", "ref-c-10", "k-c-10"),
                        pagador))
                .hasMessageContaining("vencio");
        var enOtraMoneda = new bo.aportaya.aportes.aplicacion.ComisionDePasanaku() {
            @Override
            public Optional<Cotizacion> cotizar(Pedido p) {
                var usd = Dinero.de("12.50", Moneda.USD);
                return Optional.of(new Cotizacion(
                        UUID.randomUUID(),
                        usd,
                        Dinero.cero(Moneda.USD),
                        usd,
                        T0.plus(VIGENCIA).atOffset(java.time.ZoneOffset.UTC)));
            }
        };
        assertThatThrownBy(() -> new CU21EmitirOrdenDeCobro(
                                new Datos(dsl),
                                gestor,
                                ordenes,
                                Reloj.fijo(T0),
                                new ObligacionRepositorio(),
                                enOtraMoneda)
                        .emitir(entrada(ob.id(), prov, pagador, "500.00", "ref-c-11", "k-c-11"), contextoDe(pagador)))
                .hasMessageContaining("otra moneda");
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · inválido: pagar solo la cuota (sin la comision) o de mas no acredita: el QR se paga EXACTO")
    void elQrSePagaExacto() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        emitir(
                ComisionDoble.conPorcentaje("2.50", T0),
                entrada(ob.id(), prov, pagador, "500.00", "ref-c-12", "k-c-12"),
                pagador);
        Instant ahora = T0.plusSeconds(30);

        assertThat(webhook("e-c-12a", "ref-c-12", "500.00", ahora).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(webhook("e-c-12b", "ref-c-12", "513.00", ahora).estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(ordenes.porReferencia(dsl, "ref-c-12").orElseThrow().estado())
                .isEqualTo("GENERADA");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", ob.id()))
                .isZero();
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada'"))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · inválido: la misma clave con OTRA cuota no es una segunda orden: se rechaza")
    void mismaClaveOtraCuota() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var tarifas = ComisionDoble.conPorcentaje("2.50", T0);
        emitir(tarifas, entrada(ob.id(), prov, pagador, "500.00", "ref-c-13", "k-c-13"), pagador);

        assertThatThrownBy(() ->
                        emitir(tarifas, entrada(ob.id(), prov, pagador, "400.00", "ref-c-13b", "k-c-13"), pagador))
                .hasMessageContaining("otro monto");
    }

    @Test
    @DisplayName(
            "rechaza · inválido (la base, R-BIL-37): la comision no puede ser negativa, ni toda la orden, ni mayor que cero sin cotizacion")
    void laBaseSostieneLasInvariantes() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        String base =
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia, usuario_pagador_id, monto_comision, cotizacion_comision_id)
                VALUES (gen_random_uuid(), '%s', '%s', %s, 'BOB', '%s', 'GENERADA', now(), now() + interval '1 hour', '%s', '%s', %s, %s)
                """;
        String negativa =
                base.formatted(ob.id(), prov, "100.00", "ref-n-1", "k-n-1", pagador, "-1.00", "gen_random_uuid()");
        String todaLaOrden =
                base.formatted(ob.id(), prov, "100.00", "ref-n-2", "k-n-2", pagador, "100.00", "gen_random_uuid()");
        String mayorQueLaOrden =
                base.formatted(ob.id(), prov, "100.00", "ref-n-3", "k-n-3", pagador, "150.00", "gen_random_uuid()");
        String sinCotizacion = base.formatted(ob.id(), prov, "100.00", "ref-n-4", "k-n-4", pagador, "5.00", "NULL");
        String valida =
                base.formatted(ob.id(), prov, "105.00", "ref-n-5", "k-n-5", pagador, "5.00", "gen_random_uuid()");

        assertThat(rechazaLaBase(negativa)).contains("ck_orden_cobro_monto_comision");
        assertThat(rechazaLaBase(todaLaOrden)).contains("ck_orden_cobro_comision_aparte");
        assertThat(rechazaLaBase(mayorQueLaOrden)).contains("ck_orden_cobro_comision_aparte");
        assertThat(rechazaLaBase(sinCotizacion)).contains("ck_orden_cobro_comision_aparte");
        // Control: la fila bien formada SI entra (la prueba rechaza por la restriccion, no por otra cosa).
        assertThat(rechazaLaBase(valida)).isEmpty();
    }
}
