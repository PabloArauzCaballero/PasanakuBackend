package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado.ParticipanteRetirado;
import bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado.Salida;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 y CU-65 · lo que pasa en {@code aportes} con las cuotas de quien se retira, sobre PostgreSQL y con {@code svc_aportes}. */
class CU21CuotasDelRetiradoTest extends BaseDeMoraAlAbrir {

    @Test
    @DisplayName(
            "Dado quien se retira con una cuota vencida y otra por vencer · Cuando aportes recibe su retiro · Entonces la vencida se sigue debiendo y la otra se anula sin caer en mora")
    void anulaSoloLasQueNoVencieron() {
        Grupo g = conDosPeriodos();
        UUID quien = g.p().cupos().get(0).participanteId();
        UUID vencida = cuotasDelUno(g).get(0);
        List<UUID> delDos = cuotasDelDos(g);

        assertThat(retirar(quien, LIMITE_1.plusDays(1)).anuladas()).isEqualTo(1);

        assertThat(estado(delDos.get(0))).isEqualTo("ANULADO");
        assertThat(estado(vencida)).isNotEqualTo("ANULADO");
        vencer(el(GRACIA_2.plusDays(1)));
        assertThat(estado(delDos.get(0))).isEqualTo("ANULADO");
        assertThat(avisosDeMora(delDos.get(0))).isZero();
        assertThat(estado(vencida)).isEqualTo("EN_MORA");
        assertThat(estado(delDos.get(1))).as("la de quien sigue no cambia").isEqualTo("EN_MORA");
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND motivo LIKE 'CU-65%'",
                        delDos.get(0)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un período al que solo le falta la cuota de quien se retira · Cuando aportes recibe su retiro · Entonces el período queda recaudado y avisa una sola vez")
    void completaElPeriodo() {
        Grupo g = conDosPeriodos();
        List<UUID> delDos = cuotasDelDos(g);
        pagada(delDos.get(1));
        pagada(delDos.get(2));
        var aviso = aviso(g.p().cupos().get(0).participanteId(), LIMITE_1.plusDays(1));

        assertThat(retirar(aviso)).isEqualTo(new Salida(true, 1));
        assertThat(retirar(aviso)).isEqualTo(new Salida(false, 0));
        assertThat(retirar(aviso(aviso.participanteId(), LIMITE_1.plusDays(1))).anuladas())
                .isZero();

        assertThat(recaudados(g.periodo2())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado quien pagó una parte de la cuota y se retira · Cuando aportes recibe su retiro · Entonces la cuota queda en lo que pagó, y esa plata sigue contando en el recaudo")
    void conUnaPartePagada() {
        Grupo g = conDosPeriodos();
        UUID cuota = cuotasDelDos(g).get(0);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET monto_pagado = 200, estado = 'PAGADO_PARCIAL' WHERE id = ?",
                cuota);

        assertThat(retirar(g.p().cupos().get(0).participanteId(), LIMITE_1.plusDays(1))
                        .anuladas())
                .isEqualTo(1);

        assertThat(estado(cuota)).isEqualTo("PAGADO");
        var fila = dslFixtura.fetchOne(
                "SELECT monto_esperado, saldo_pendiente FROM aportes.obligacion_aporte WHERE id = ?", cuota);
        assertThat(fila.get(0, BigDecimal.class)).isEqualByComparingTo("200.00");
        assertThat(fila.get(1, BigDecimal.class)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un retiro que se procesa antes que la apertura del período · Cuando llega la apertura con esa persona adentro · Entonces su cuota nace anulada y las demás no")
    void laAperturaLlegaTarde() {
        Grupo g = grupoConPeriodoUnoGenerado(3);
        assertThat(retirar(g.p().cupos().get(0).participanteId(), LIMITE_1.plusDays(1))
                        .anuladas())
                .isZero();

        abrirElDos(g);

        assertThat(cuotasDelDos(g)).extracting(this::estado).containsExactly("ANULADO", "PENDIENTE", "PENDIENTE");
    }

    @Test
    @DisplayName(
            "Dado quien se retira con una cuota cuyo pago espera el débito · Cuando aportes recibe su retiro · Entonces la cuota no se toca, y se anula sola si el pago se rechaza o queda pagada si se confirma")
    void conUnPagoEsperandoElDebito() {
        Grupo g = conDosPeriodos();
        List<UUID> delDos = cuotasDelDos(g);
        UUID seRechaza = delDos.get(0);
        UUID seConfirma = delDos.get(1);
        UUID pagoRechazado = pagoEnProceso(seRechaza);
        UUID pagoConfirmado = pagoEnProceso(seConfirma);

        assertThat(retirar(g.p().cupos().get(0).participanteId(), LIMITE_1.plusDays(1))
                        .anuladas())
                .isZero();
        assertThat(retirar(g.p().cupos().get(1).participanteId(), LIMITE_1.plusDays(1))
                        .anuladas())
                .isZero();
        assertThat(retomar()).as("mientras esperan, no se tocan").isZero();
        assertThat(estado(seRechaza)).isEqualTo("PENDIENTE");

        resolver(pagoRechazado, "RECHAZADO");
        resolver(pagoConfirmado, "ACREDITADO");
        pagada(seConfirma);

        assertThat(retomar()).isEqualTo(1);
        assertThat(retomar()).isZero();
        assertThat(estado(seRechaza)).isEqualTo("ANULADO");
        assertThat(estado(seConfirma)).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName(
            "Dado quien tiene una cuota que venció ayer y otra que vence hoy · Cuando se pregunta qué tiene vencido · Entonces figura la de ayer, aunque esté en gracia, y no la de hoy")
    void loVencidoMiraLaFecha() {
        Grupo g = conDosPeriodos();
        UUID quien = g.p().cupos().get(0).participanteId();
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO', monto_pagado = monto_esperado WHERE participante_id = ? AND periodo_id <> ?",
                quien,
                g.periodo2());
        UUID cuota = cuotasDelDos(g).get(0);

        venceHace(cuota, 0);
        assertThat(vencido(quien)).isEqualByComparingTo("0.00");
        venceHace(cuota, 1);
        assertThat(estado(cuota)).isEqualTo("PENDIENTE");
        assertThat(vencido(quien)).isPositive();
        pagada(cuota);
        assertThat(vencido(quien)).isEqualByComparingTo("0.00");
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private static void venceHace(UUID cuota, int dias) {
        dslFixtura.execute(
                """
                UPDATE aportes.obligacion_aporte
                   SET fecha_vencimiento = (now() AT TIME ZONE 'America/La_Paz')::date - ?::int,
                       fecha_fin_gracia = (now() AT TIME ZONE 'America/La_Paz')::date + 5
                 WHERE id = ?
                """,
                dias,
                cuota);
    }

    private static BigDecimal vencido(UUID participante) {
        return new bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio()
                .de(dslFixtura, participante)
                .vencido();
    }

    private Grupo conDosPeriodos() {
        Grupo g = grupoConPeriodoUnoGenerado(3);
        abrirElDos(g);
        return g;
    }

    private void abrirElDos(Grupo g) {
        procesar(evento(periodo(g.p(), g.periodo2(), 2, LIMITE_2, GRACIA_2)), el(LIMITE_1));
    }

    private List<UUID> cuotasDelDos(Grupo g) {
        return g.p().cupos().stream()
                .map(c -> (UUID) dslFixtura.fetchValue(
                        "SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ? AND cupo_id = ?",
                        g.periodo2(),
                        c.cupoId()))
                .toList();
    }

    private static ParticipanteRetirado aviso(UUID participante, LocalDate dia) {
        return new ParticipanteRetirado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                participante,
                dia.atTime(12, 0).atZone(Reloj.ZONA).toInstant());
    }

    private Salida retirar(UUID participante, LocalDate dia) {
        return retirar(aviso(participante, dia));
    }

    private Salida retirar(ParticipanteRetirado aviso) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return retirados(Reloj.delSistema()).procesar(aviso);
        });
    }

    private int retomar() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return retirados(Reloj.delSistema())
                    .retomar(
                            100,
                            new bo.aportaya.plataforma.dominio.Traza(
                                    UUID.randomUUID().toString()));
        });
    }

    private static UUID pagoEnProceso(UUID cuota) {
        return (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          clave_idempotencia)
                VALUES (?, 100.00, 'BOB', 'BILLETERA_MOVIL', 'EN_PROCESO', now(), 'ref-' || gen_random_uuid(),
                        gen_random_uuid()::text)
                RETURNING id
                """,
                cuota);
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

    private int recaudados(UUID periodo) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.periodo_recaudado' AND agregado_id = ?",
                periodo);
    }
}
