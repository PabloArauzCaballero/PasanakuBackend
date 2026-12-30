package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo.Salida;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-25 · a quien le aceptan el descargo no se le cobra el recargo. Con {@code svc_aportes} y la corrida diaria real. */
class CU21RecargoPorDescargoTest extends BaseDeRecargoPorDescargo {

    private UUID paga(Caso c, UUID recargo, String monto) {
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                recargo,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.de("0.00", Moneda.BOB),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(c.usuario())))
                .pagoId();
    }

    private static UUID pagoEnProceso(Caso c, UUID recargo) {
        return (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          clave_idempotencia, registrado_por)
                VALUES (?, 10.00, 'BOB', 'BILLETERA_MOVIL', 'EN_PROCESO', now(), 'ref-' || gen_random_uuid(),
                        gen_random_uuid()::text, ?)
                RETURNING id
                """,
                recargo,
                c.usuario());
    }

    private static void resolver(UUID pago, String estado) {
        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_PROCESO', ?, 'prueba', now())
                """,
                pago,
                estado);
    }

    private List<UUID> porDevolver() {
        return transaccion
                .execute(t -> devolverCU().listar(Optional.empty(), 100, contextoDe(fixtura.usuario())))
                .stream()
                .map(p -> p.recargoId())
                .toList();
    }

    @Test
    @DisplayName(
            "compensa: el recargo impago queda ANULADO, deja de contar como vencido, avisa una vez y no se vuelve a crear")
    void impago() {
        Caso c = vencida();
        corridaDiaria();
        UUID recargo = recargoDe(c);
        // La cuota ya se pago: lo unico que frenaba a la persona era el recargo.
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO' WHERE id = ?",
                c.cuota().id());
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = current_date - 5 WHERE id = ?", recargo);
        var estados = new EstadoDelParticipanteRepositorio();
        assertThat(estados.de(dslFixtura, c.cuota().participanteId()).vencido()).isEqualByComparingTo("10.00");
        var aviso = desestimado(c);

        assertThat(llega(aviso)).isEqualTo(new Salida(true, 1));
        assertThat(llega(aviso)).as("el mismo mensaje").isEqualTo(new Salida(false, 0));
        llega(desestimado(c));

        assertThat(estado(recargo)).isEqualTo("ANULADO");
        assertThat(estados.de(dslFixtura, c.cuota().participanteId()).vencido()).isEqualByComparingTo("0.00");
        assertThat(estados.de(dslFixtura, c.cuota().participanteId()).obligacionesAbiertas())
                .isZero();
        assertThat(avisos(recargo)).containsExactly("aportes.recargo_anulado 10.00");
        assertThat(porDevolver()).isEmpty();
        corridaDiaria();
        assertThat(recargos(c)).isEqualTo(1);
        assertThat(retomar()).isZero();
    }

    @Test
    @DisplayName("compensa: si el expediente era sobre el recargo mismo, tambien se anula y no se vuelve a crear")
    void expedienteSobreElRecargo() {
        Caso c = vencida();
        corridaDiaria();
        UUID recargo = recargoDe(c);

        llega(new bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo.AtrasoDesestimado(
                UUID.randomUUID(), UUID.randomUUID(), recargo, c.usuario()));
        corridaDiaria();

        assertThat(estado(recargo)).isEqualTo("ANULADO");
        assertThat(recargos(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("fuera de orden: si el aviso llega antes de que exista el recargo, la corrida diaria no lo crea")
    void antesDelRecargo() {
        Caso c = vencida();

        assertThat(llega(desestimado(c))).isEqualTo(new Salida(true, 0));
        corridaDiaria();

        assertThat(recargos(c)).isZero();
    }

    @Test
    @DisplayName(
            "compensa: el recargo ya pagado no se toca, queda en la lista de Tesoreria y la persona recibe el otro aviso")
    void yaPagado() {
        Caso c = vencida();
        corridaDiaria();
        UUID recargo = recargoDe(c);
        paga(c, recargo, "10.00");
        assertThat(porDevolver())
                .as("sin descargo aceptado, no hay nada que devolver")
                .isEmpty();

        llega(desestimado(c));

        assertThat(estado(recargo)).isEqualTo("PAGADO");
        assertThat(porDevolver()).containsExactly(recargo);
        assertThat(avisos(recargo)).containsExactly("aportes.recargo_por_devolver 10.00");
        assertThat(contar("SELECT count(*)::int FROM aportes.reembolso")).isZero();
    }

    @Test
    @DisplayName("cuadre: pagado en parte, el resto deja de deberse y por devolver queda exactamente lo que pago")
    void pagoParcial() {
        Caso c = vencida();
        corridaDiaria();
        UUID recargo = recargoDe(c);
        paga(c, recargo, "4.00");

        llega(desestimado(c));

        assertThat(estado(recargo)).isEqualTo("PAGADO");
        assertThat(contar("SELECT (saldo_pendiente * 100)::int FROM aportes.obligacion_aporte WHERE id = ?", recargo))
                .isZero();
        assertThat(avisos(recargo)).containsExactly("aportes.recargo_por_devolver 4.00");
        var lista = transaccion.execute(t -> devolverCU().listar(Optional.empty(), 100, contextoDe(fixtura.usuario())));
        assertThat(lista).singleElement().satisfies(p -> assertThat(p.monto())
                .isEqualTo(Dinero.de("4.00", Moneda.BOB)));
    }

    @Test
    @DisplayName(
            "concurrencia: con un pago esperando el debito no se toca; rechazado se anula, confirmado queda por devolver")
    void pagoEsperandoElDebito() {
        for (boolean confirmado : new boolean[] {false, true}) {
            Caso c = vencida();
            corridaDiaria();
            UUID recargo = recargoDe(c);
            UUID pago = pagoEnProceso(c, recargo);

            assertThat(llega(desestimado(c)).recargos()).isZero();
            assertThat(retomar()).isZero();
            assertThat(estado(recargo)).isEqualTo("PENDIENTE");

            resolver(pago, confirmado ? "ACREDITADO" : "RECHAZADO");
            if (confirmado) {
                dslFixtura.execute(
                        "UPDATE aportes.obligacion_aporte SET monto_pagado = monto_esperado, estado = 'PAGADO' WHERE id = ?",
                        recargo);
            }
            assertThat(retomar()).isEqualTo(1);
            assertThat(retomar()).isZero();

            assertThat(estado(recargo)).isEqualTo(confirmado ? "PAGADO" : "ANULADO");
            assertThat(avisos(recargo))
                    .containsExactly(
                            confirmado ? "aportes.recargo_por_devolver 10.00" : "aportes.recargo_anulado 10.00");
            assertThat(porDevolver().contains(recargo)).isEqualTo(confirmado);
        }
    }

    @Test
    @DisplayName(
            "concurrencia: pagar y anular a la vez, gana uno solo; lo pagado nunca queda sin su recargo ni fuera de la lista")
    void pagarContraAnular() throws Exception {
        for (int vuelta = 0; vuelta < 6; vuelta++) {
            Caso c = vencida();
            corridaDiaria();
            UUID recargo = recargoDe(c);
            var salida = new CountDownLatch(1);
            var pago = CompletableFuture.supplyAsync(() -> {
                esperar(salida);
                return catchThrowable(() -> paga(c, recargo, "10.00"));
            });
            var anulacion = CompletableFuture.supplyAsync(() -> {
                esperar(salida);
                return llega(desestimado(c));
            });
            salida.countDown();
            boolean pagado = pago.get(30, TimeUnit.SECONDS) == null;
            anulacion.get(30, TimeUnit.SECONDS);
            retomar();

            assertThat(estado(recargo)).isEqualTo(pagado ? "PAGADO" : "ANULADO");
            assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", recargo))
                    .isEqualTo(pagado ? 1 : 0);
            assertThat(porDevolver().contains(recargo)).isEqualTo(pagado);
            assertThat(avisos(recargo)).hasSize(1);
        }
    }

    @Test
    @DisplayName(
            "Dado un recargo quitado por una suspensión · Cuando se acepta su descargo · Entonces no se cuenta una segunda anulación")
    void yaQuitadoPorSuspension() {
        Caso c = vencida();
        corridaDiaria();
        UUID recargo = recargoDe(c);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?", recargo);
        dslFixtura.execute(
                "INSERT INTO aportes.evento_consumido (id_evento, consumidor) VALUES (?, 'aportes.recargo-anulado-por-suspension')",
                recargo);

        llega(desestimado(c));

        assertThat(avisos(recargo)).isEmpty();
        assertThat(retomar()).isZero();
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
