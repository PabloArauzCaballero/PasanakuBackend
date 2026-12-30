package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-BIL-51 con CU-245 · un reverso sin saldo no mueve plata, pero ya anota que se debe: esa cuota no vuelve otra vez por un
 * reembolso ni por el cierre del grupo. Datos sinteticos.
 */
class CU245UnaSolaDevolucionTest extends BaseDeReparto {

    /** {@code c} puso Bs 100, que ya salieron en la entrega de {@code a}. */
    private record Caso(Aporte a, Aporte c, AporteCobrado cuota, UUID entrega, UUID transaccion) {}

    private Caso caso() {
        var a = aporte("1000.00");
        var c = companero(a);
        var cuota = cobrado(c, "100.00");
        procesar(cuota);
        UUID entrega = UUID.randomUUID();
        entregar(entrega(entrega, a.grupo(), "100.00", "0.00"));
        UUID transaccion = (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = 'aporte-cobrado:' || ?::text",
                cuota.pagoId());
        return new Caso(a, c, cuota, entrega, transaccion);
    }

    /** Otra persona repone la billetera del grupo: sin la regla, la devolucion saldria de su plata. */
    private void conPlataAjena(Caso k) {
        procesar(cobrado(k.a(), "100.00"));
    }

    private SalidaReverso reversar(UUID transaccion) {
        var pide = operadorDe(fixtura.usuario());
        var autoriza = operadorDe(fixtura.usuario());
        var solicitud = conRolReal(() -> reversoCU.solicitar(
                new EntradaReverso(
                        UUID.randomUUID().toString(),
                        transaccion,
                        "ERROR_OPERATIVO",
                        "se cobro por error a la persona"),
                reversoCU.porComprobar(transaccion, pide),
                pide));
        return conRolReal(() ->
                reversoCU.autorizar(solicitud.solicitudId(), reversoCU.porComprobar(transaccion, autoriza), autoriza));
    }

    private Resultado reembolsar(Caso k) {
        var pedido = reembolso(k.cuota(), "100.00");
        return conRolReal(() -> reembolsos.procesar(pedido)).resultado();
    }

    private static String motivoAvisado(String tipo, Caso k) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT payload->>'motivo' FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND payload->>'pagoId' = ?",
                tipo,
                k.cuota().pagoId().toString()));
    }

    private int restituciones(Caso k) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ? AND transaccion_reverso_id IS NULL",
                k.transaccion());
    }

    @Test
    @DisplayName("rechaza · reverso sin saldo y despues reembolso: no se devuelve, ni escribiendo directo en la base")
    void reversoYDespuesReembolso() {
        var k = caso();
        assertThat(reversar(k.transaccion()).generaObligacionDeRestitucion()).isTrue();
        conPlataAjena(k);
        var antes = saldoDelLibro(k.c().billetera());

        assertThat(reembolsar(k)).isEqualTo(Resultado.RECHAZADO);

        assertThat(motivoAvisado("nucleo_financiero.reembolso_rechazado", k)).isEqualTo("APORTE_EN_RESTITUCION");
        assertThat(saldoDelLibro(k.c().billetera())).isEqualByComparingTo(antes);
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.devolucion_de_movimiento (transaccion_original_id, via, monto, moneda, solicitud_retiro_id)
                        VALUES (?, 'CIERRE', 1, 'BOB', gen_random_uuid())""",
                        k.transaccion())))
                .hasStackTraceContaining("R-BIL-51");
    }

    @Test
    @DisplayName(
            "rechaza · reembolso primero y despues reverso sin saldo: no queda restitucion, tampoco directo en la base")
    void reembolsoYDespuesReverso() {
        var k = caso();
        conPlataAjena(k);
        assertThat(reembolsar(k)).isEqualTo(Resultado.APLICADO);

        var rechazo = catchThrowable(() -> reversar(k.transaccion()));

        assertThat(rechazo).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) rechazo).codigo().toString()).isEqualTo("AP-CU14-01");
        assertThat(restituciones(k)).isZero();
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.reverso_transaccion
                            (transaccion_original_id, autorizada_por, tipo, motivo, monto_reversado, estado)
                        VALUES (?, ?, 'ERROR_OPERATIVO', 'directo en la base', 100, 'EJECUTADO')""",
                        k.transaccion(),
                        fixtura.usuario())))
                .hasStackTraceContaining("R-BIL-51");
    }

    @Test
    @DisplayName("concurrencia: reembolso y reverso a la vez comprometen la cuota una sola vez")
    void aLaVez() {
        for (int i = 0; i < 10; i++) {
            var k = caso();
            var pide = operadorDe(fixtura.usuario());
            var autoriza = operadorDe(fixtura.usuario());
            var solicitud = conRolReal(() -> reversoCU.solicitar(
                    new EntradaReverso(
                            UUID.randomUUID().toString(),
                            k.transaccion(),
                            "ERROR_OPERATIVO",
                            "se cobro por error" + " a la persona"),
                    reversoCU.porComprobar(k.transaccion(), pide),
                    pide));
            var comprobados = conRolReal(() -> reversoCU.porComprobar(k.transaccion(), autoriza));
            var pedido = reembolso(k.cuota(), "100.00");
            conPlataAjena(k);

            var reverso = CompletableFuture.runAsync(
                    () -> conRolReal(() -> reversoCU.autorizar(solicitud.solicitudId(), comprobados, autoriza)));
            var devolucion = CompletableFuture.supplyAsync(
                    () -> conRolReal(() -> reembolsos.procesar(pedido)).resultado());
            var fallo = catchThrowable(reverso::join);
            boolean reembolsado = devolucion.join() == Resultado.APLICADO;
            // Con plata en el grupo el reverso la mueve; lo que no puede pasar es que las dos cuenten.
            int reversos = contar(
                    "SELECT count(*)::int FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ?",
                    k.transaccion());

            assertThat(reversos + (reembolsado ? 1 : 0)).isEqualTo(1);
            assertThat(fallo == null).isEqualTo(!reembolsado);
        }
    }

    @Test
    @DisplayName(
            "concurrencia: sin saldo, restitucion y reembolso a la vez: queda la restitucion y el reembolso no paga")
    void aLaVezSinSaldo() {
        for (int i = 0; i < 5; i++) {
            var k = caso();
            var reverso = CompletableFuture.supplyAsync(() -> reversar(k.transaccion()));
            var devolucion = CompletableFuture.supplyAsync(() -> catchThrowable(() -> reembolsar(k)));

            assertThat(reverso.join().generaObligacionDeRestitucion()).isTrue();
            devolucion.join();

            assertThat(restituciones(k)).isEqualTo(1);
            assertThat(contar(
                            "SELECT count(*)::int FROM nucleo_financiero.devolucion_de_movimiento WHERE transaccion_original_id = ?",
                            k.transaccion()))
                    .isZero();
        }
    }

    @Test
    @DisplayName("compensa: si la restitucion queda RECHAZADA, la cuota vuelve a poder devolverse")
    void rechazadaDevuelveLoDevolvible() {
        var k = caso();
        UUID reverso = reversar(k.transaccion()).reversoId();
        conPlataAjena(k);
        assertThat(reembolsar(k)).isEqualTo(Resultado.RECHAZADO);

        // Hoy ningun camino de la aplicacion la rechaza: se escribe directo, como lo haria una correccion.
        dslFixtura.execute(
                "UPDATE nucleo_financiero.reverso_transaccion SET estado = 'RECHAZADO' WHERE id = ?", reverso);

        assertThat(reembolsar(k)).isEqualTo(Resultado.APLICADO);
    }

    @Test
    @DisplayName("compensa: el cierre del grupo no espera ni vuelve a pagar la cuota que ya quedo como restitucion")
    void elCierreNoLaPagaNiSeCuelga() {
        var k = caso();
        assertThat(reversar(k.transaccion()).generaObligacionDeRestitucion()).isTrue();
        conPlataAjena(k);
        var antes = saldoDelLibro(k.c().billetera());
        UUID retiro = UUID.randomUUID();

        repartir(new GrupoTerminado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                k.a().grupo(),
                bs("100.00"),
                List.of(new TurnoCobrado(1, k.entrega(), k.a().participante(), k.a().usuario())),
                List.of(new Retirado(retiro, k.c().participante(), k.c().usuario(), bs("100.00"), Optional.empty())),
                List.of()));

        assertThat(saldoDelLibro(k.c().billetera())).isEqualByComparingTo(antes);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?",
                        retiro))
                .isZero();
        assertThat(dslFixtura
                        .fetchValue(
                                "SELECT estado FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ?",
                                k.a().grupo())
                        .toString())
                .isEqualTo("REPARTIDO");
        assertThat(motivoAvisado("nucleo_financiero.aporte_cerrado", k)).isEqualTo("APORTE_EN_RESTITUCION");
    }

    @Test
    @DisplayName("rechaza · una entrega que quedo como restitucion y el banco devuelve no se da por ya devuelta")
    void entregaConRestitucionYDevueltaPorElBanco() {
        var k = caso();
        UUID asiento = (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", k.entrega());
        // La restitucion de una entrega se escribe directo, con la forma que deja CU-14 cuando no hay saldo.
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.reverso_transaccion
                    (transaccion_original_id, autorizada_por, tipo, motivo, monto_reversado, estado)
                SELECT id, ?, 'ERROR_OPERATIVO', 'restitucion sintetica', monto_total, 'EJECUTADO'
                  FROM nucleo_financiero.transaccion_billetera WHERE asiento_contable_id = ?""",
                fixtura.usuario(),
                asiento);

        var rechazo = catchThrowable(() -> devolver(devolucion(k.entrega(), k.a().grupo(), 1, "100.00", "0.00")));

        assertThat(rechazo).isInstanceOf(ErrorDeNegocio.class);
        assertThat(((ErrorDeNegocio) rechazo).codigo().toString()).isEqualTo("AP-CU14-01");
    }
}
