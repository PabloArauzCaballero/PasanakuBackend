package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-BIL-51 · la entrega que devolvio el banco queda anotada como cualquier otra devolucion: CU-14 no la devuelve otra vez, ni al
 * reves. Cada paso confirma su transaccion con el rol del servicio y los disparadores de la base. Datos sinteticos.
 */
class CU24DevolucionAnotadaTest extends BaseDeEntregas {

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static void reversarConPersonas(UUID original) {
        var entrada = new EntradaReverso(
                UUID.randomUUID().toString(), original, "ERROR_OPERATIVO", "se hizo por error y se devuelve completo");
        var pide = operador();
        var autoriza = operador();
        var pedida = conRolReal(() -> reversoCU.solicitar(entrada, reversoCU.porComprobar(original, pide), pide));
        conRolReal(
                () -> reversoCU.autorizar(pedida.solicitudId(), reversoCU.porComprobar(original, autoriza), autoriza));
    }

    private int anotadas(UUID original) {
        return contar(
                """
                SELECT count(*) FROM nucleo_financiero.devolucion_de_movimiento d
                  JOIN nucleo_financiero.transaccion_billetera o ON o.id = d.transaccion_original_id
                 WHERE o.id = ? AND d.via = 'REVERSO' AND d.monto = o.monto_total AND d.moneda = o.moneda
                """,
                original);
    }

    @Test
    @DisplayName(
            "Dada una entrega que el banco devolvió · Cuando una persona quiere reversarla · Entonces CU-14 la rechaza (AP-CU14-01) y la plata vuelve una sola vez")
    void cu14NoLaDevuelveOtraVez() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID movimiento = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"))
                .transaccionId()
                .orElseThrow();

        UUID espejo = devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"))
                .transaccionId()
                .orElseThrow();

        assertThat(anotadas(movimiento)).isEqualTo(1);
        assertThat(codigo(catchThrowable(() -> reversarConPersonas(movimiento))))
                .isEqualTo("AP-CU14-01");
        assertThat(codigo(catchThrowable(() -> reversarConPersonas(espejo)))).isEqualTo("AP-CU14-01");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName(
            "Dada una entrega que una persona ya reversó · Cuando el banco avisa que la devolvió · Entonces no vuelve otra vez, y el pago nuevo sale")
    void elBancoNoLaDevuelveOtraVez() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID movimiento = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"))
                .transaccionId()
                .orElseThrow();
        reversarConPersonas(movimiento);

        assertThat(devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00")).resultado())
                .isEqualTo(Resultado.YA_APLICADA);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(anotadas(movimiento)).isEqualTo(1);
        assertThat(asientosDe(id)).isEqualTo(2);

        assertThat(entregar(pago(id, a.grupo(), 2, "500.00", "0.00")).resultado())
                .isEqualTo(Resultado.APLICADA);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un reverso pedido y todavía sin autorizar · Cuando el banco devuelve la entrega · Entonces la plata vuelve por el banco y autorizarlo después se rechaza")
    void conUnReversoSinAutorizar() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID movimiento = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"))
                .transaccionId()
                .orElseThrow();
        var pide = operador();
        var autoriza = operador();
        var pedida = conRolReal(() -> reversoCU.solicitar(
                new EntradaReverso(
                        UUID.randomUUID().toString(), movimiento, "ERROR_OPERATIVO", "se hizo por error y se devuelve"),
                reversoCU.porComprobar(movimiento, pide),
                pide));

        assertThat(devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00")).resultado())
                .isEqualTo(Resultado.APLICADA);

        assertThat(codigo(catchThrowable(() -> conRolReal(() -> reversoCU.autorizar(
                        pedida.solicitudId(), reversoCU.porComprobar(movimiento, autoriza), autoriza)))))
                .isEqualTo("AP-CU14-01");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
        assertThat(anotadas(movimiento)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: si ese movimiento ya volvió por otra vía, la devolución no deja ni asiento ni movimiento ni marca")
    void yaVolvioPorOtraVia() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID movimiento = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"))
                .transaccionId()
                .orElseThrow();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.devolucion_de_movimiento
                    (transaccion_original_id, via, monto, moneda, solicitud_retiro_id)
                VALUES (?, 'CIERRE', 500.00, 'BOB', gen_random_uuid())""",
                movimiento);

        var aviso = devolucion(id, a.grupo(), 1, "500.00", "0.00");
        assertThat(codigo(catchThrowable(() -> devolver(aviso)))).isEqualTo("AP-CU14-01");
        assertThat(asientosDe(id)).isEqualTo(1);
        assertThat(marcas(aviso.eventoId())).isZero();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("concurrencia: el banco y una persona devuelven la misma entrega a la vez: vuelve una sola vez")
    void elBancoYUnaPersonaALaVez() {
        for (int i = 0; i < 5; i++) {
            var a = conPozo("500.00");
            UUID id = UUID.randomUUID();
            UUID movimiento = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"))
                    .transaccionId()
                    .orElseThrow();

            List<Supplier<Object>> actos =
                    List.of(() -> devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00")), () -> {
                        reversarConPersonas(movimiento);
                        return null;
                    });
            var hechos = actos.stream()
                    .map(acto -> CompletableFuture.runAsync(() -> catchThrowable(acto::get)))
                    .toList();
            hechos.forEach(CompletableFuture::join);
            // El aviso del banco se reintenta hasta que entra; repetirlo no cambia nada.
            devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"));

            assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("500.00");
            assertThat(anotadas(movimiento)).isEqualTo(1);
            assertThat(asientosDe(id)).isEqualTo(2);
        }
    }
}
