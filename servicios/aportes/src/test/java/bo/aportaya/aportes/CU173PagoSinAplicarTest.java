package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado.Estado;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-173 · toda plata que la pasarela confirma queda registrada, con el aviso firmado y PostgreSQL real. */
class CU173PagoSinAplicarTest extends BaseDePagosSinAplicar {

    @Test
    @DisplayName(
            "Dado un QR vencido cuya cuota se sigue debiendo · Cuando la pasarela confirma el pago · Entonces la cuota queda pagada una sola vez y nada queda sin aplicar")
    void vencidaConCuotaPendiente() {
        var c = cuota("250.00");
        qr(c, "ref-1", "250.00");
        assertThat(aviso("e-1", "ref-1", "250.00", TARDE).estado()).isEqualTo(Estado.PROCESADO);
        assertThat(aviso("e-1", "ref-1", "250.00", TARDE).estado()).isEqualTo(Estado.DUPLICADO);

        assertThat(pagado(c)).isEqualByComparingTo("250.00");
        assertThat(filas()).isZero();
        assertThat(eventos("aportes.aporte_cobrado")).isEqualTo(1);
        assertThat(eventos("aportes.pago_por_aplicar_registrado")).isZero();
    }

    @Test
    @DisplayName(
            "Dado un pago confirmado de una cuota que ya estaba pagada · Cuando llega el aviso, una o más veces · Entonces queda una sola fila con su asiento y nadie cobra dos veces")
    void cuotaYaPagada() {
        var c = cuota("250.00");
        qr(c, "ref-a", "250.00");
        qr(c, "ref-b", "250.00");
        aviso("e-a", "ref-a", "250.00", T0);

        assertThat(aviso("e-b", "ref-b", "250.00", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(aviso("e-b", "ref-b", "250.00", T0).estado()).isEqualTo(Estado.DUPLICADO);

        assertThat(pagado(c)).isEqualByComparingTo("250.00");
        assertThat(motivos()).containsExactly("CUOTA_CERRADA");
        assertThat(eventos("aportes.pago_por_aplicar_registrado")).isEqualTo(1);
        assertThat(eventos("aportes.pago_sin_aplicar")).isEqualTo(1);
        // El asiento propuesto cuadra y es de pasivo: la plata esta y se la debemos a alguien.
        assertThat(dslFixtura
                        .fetch(
                                """
                        SELECT (p->>'cuenta') || ' ' || (p->>'debe') || ' ' || (p->>'haber')
                          FROM aportes.evento_dominio e, jsonb_array_elements(e.payload->'asiento'->'partidas') p
                         WHERE e.tipo = 'aportes.pago_por_aplicar_registrado' ORDER BY 1""")
                        .getValues(0, String.class))
                .containsExactly("CUSTODIA_DE_PAGOS 250.00 0.00", "PAGOS_POR_APLICAR 0.00 250.00");
    }

    @Test
    @DisplayName("rechaza un aviso firmado que no confirma el pago: queda guardado, no acredita ni registra dinero")
    void loQueNoConfirmaNoEsDinero() {
        var c = cuota("250.00");
        qr(c, "ref-r", "250.00");

        for (String tipo : java.util.List.of("pago.rechazado", "pago.vencido", "PAGO.ACREDITADO", "")) {
            assertThat(avisoDeTipo(tipo, "e-r-" + tipo, "ref-r", "250.00").estado())
                    .isEqualTo(Estado.DESCARTADO);
            assertThat(avisoDeTipo(tipo, "e-n-" + tipo, "ref-nadie", "250.00").estado())
                    .isEqualTo(Estado.DESCARTADO);
        }
        assertThat(pagado(c)).isZero();
        assertThat(motivos()).isEmpty();
        assertThat(eventos("aportes.pago_por_aplicar_registrado")).isZero();

        // Y no estorba al bueno: la confirmacion que llega despues si acredita.
        assertThat(aviso("e-r-ok", "ref-r", "250.00", T0).estado()).isEqualTo(Estado.PROCESADO);
        assertThat(pagado(c)).isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName(
            "Dado un aviso con otro importe, sin importe legible, o de una orden que no existe · Cuando llega con firma válida · Entonces queda registrado con su motivo y la cuota no cambia")
    void loQueNoCoincide() {
        var c = cuota("250.00");
        qr(c, "ref-2", "250.00");
        assertThat(aviso("e-2", "ref-2", "249.99", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(aviso("e-3", "ref-2", "no-es-un-numero", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(aviso("e-4", "ref-2", "0.00", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(aviso("e-5", "ref-nadie", "80.00", T0).estado()).isEqualTo(Estado.SIN_APLICAR);

        assertThat(motivos())
                .containsExactlyInAnyOrder(
                        "IMPORTE_DISTINTO", "IMPORTE_ILEGIBLE", "IMPORTE_ILEGIBLE", "ORDEN_INEXISTENTE");
        assertThat(pagado(c)).isZero();
        // Sin importe no hay asiento que proponer; sin orden no hay a quien avisarle.
        assertThat(eventos("aportes.pago_por_aplicar_registrado")).isEqualTo(2);
        assertThat(eventos("aportes.pago_sin_aplicar")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una firma inválida: no deja ni una fila")
    void firmaMala() {
        var c = cuota("250.00");
        qr(c, "ref-3", "250.00");
        assertThat(avisoSinFirma("e-6", "ref-3", "249.00").estado()).isEqualTo(Estado.FIRMA_INVALIDA);
        assertThat(filas()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un QR pagado mientras la misma cuota se estaba pagando con saldo · Cuando ese débito no sale · Entonces el QR se aplica solo; si sale, queda para Tesorería")
    void mientrasSePagaConSaldo() {
        var falla = cuota("250.00");
        var sale = cuota("100.00");
        qr(falla, "ref-4", "250.00");
        qr(sale, "ref-5", "100.00");
        UUID queFalla = pagarConSaldo(falla, "250.00");
        UUID queSale = pagarConSaldo(sale, "100.00");
        assertThat(aviso("e-7", "ref-4", "250.00", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(aviso("e-8", "ref-5", "100.00", T0).estado()).isEqualTo(Estado.SIN_APLICAR);
        assertThat(motivos()).containsExactly("PAGO_EN_PROCESO", "PAGO_EN_PROCESO");

        assertThat(aplicarEnEspera()).as("todavia no se sabe").isZero();

        resolver(queFalla, PagoEnProcesoRepositorio.RECHAZADO);
        resolver(queSale, PagoEnProcesoRepositorio.ACREDITADO);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 100, estado = 'PAGADO' WHERE id = ?", sale.id());

        assertThat(aplicarEnEspera()).isEqualTo(1);
        assertThat(aplicarEnEspera()).as("una sola vez").isZero();
        assertThat(pagado(falla)).isEqualByComparingTo("250.00");
        assertThat(eventos("aportes.pago_por_aplicar_reversada")).isEqualTo(1);
        assertThat(eventos("aportes.pago_sin_aplicar_resuelto")).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM aportes.pago_sin_aplicar WHERE estado = 'PENDIENTE'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: dos QR de la misma cuota y el mismo aviso repetido, todos a la vez: una cuota pagada, una fila sin aplicar y ningún aviso perdido")
    void todosALaVez() {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            var c = cuota("250.00");
            String a = "ca-" + vuelta;
            String b = "cb-" + vuelta;
            qr(c, a, "250.00");
            qr(c, b, "250.00");
            var tareas = IntStream.range(0, 8)
                    .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                        String cual = i % 2 == 0 ? a : b;
                        return aviso("e-" + cual, cual, "250.00", TARDE).estado();
                    }))
                    .toList();
            List<Estado> estados = tareas.stream().map(CompletableFuture::join).toList();

            assertThat(estados).containsOnlyOnce(Estado.PROCESADO).containsOnlyOnce(Estado.SIN_APLICAR);
            assertThat(pagado(c)).isEqualByComparingTo("250.00");
            assertThat(contar(
                            "SELECT count(*)::int FROM aportes.pago_sin_aplicar WHERE obligacion_id = ? AND monto = 250",
                            c.id()))
                    .isEqualTo(1);
        }
    }

    @Test
    @DisplayName("rechaza: la base no deja editar lo recibido, borrarlo ni resolverlo dos veces")
    void laBaseLoSostiene() {
        aviso("e-9", "ref-nadie", "80.00", T0);
        assertThat(rechazaLaBase("UPDATE aportes.pago_sin_aplicar SET monto = 8"))
                .contains("R-BIL-41");
        assertThat(rechazaLaBase("DELETE FROM aportes.pago_sin_aplicar")).contains("R-BIL-41");
        assertThat(rechazaLaBase("UPDATE aportes.pago_sin_aplicar SET estado = 'APLICADO', resuelto_en = now()"))
                .contains("ck_pago_sin_aplicar_cierre");
        dslFixtura.execute("UPDATE aportes.pago_sin_aplicar SET estado = 'ANULADO', resuelto_en = now()");
        assertThat(rechazaLaBase("UPDATE aportes.pago_sin_aplicar SET estado = 'PENDIENTE', resuelto_en = NULL"))
                .contains("R-BIL-41");
    }
}
