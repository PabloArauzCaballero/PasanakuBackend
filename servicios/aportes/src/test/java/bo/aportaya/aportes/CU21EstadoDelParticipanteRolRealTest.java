package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** ADR-093 · el estado de cuotas de una persona con {@code svc_aportes}: el propio se ve y el ajeno sale vacio (404). */
class CU21EstadoDelParticipanteRolRealTest extends BaseDeObligacionesDelParticipante {

    private ConsultarEstadoDelParticipante estados;

    @BeforeEach
    void armarEstados() {
        estados = new ConsultarEstadoDelParticipante(
                datosDelServicio, new EstadoDelParticipanteRepositorio(), pertenenciaDelServicio);
    }

    @Test
    @DisplayName("rls · la titular ve su cuota abierta con su importe y moneda")
    void elPropio() {
        Caso c = caso();

        assertThat(estados.delUsuario(c.primera().participanteId(), como(c.usuario())))
                .hasValueSatisfying(e -> {
                    assertThat(e.obligacionesAbiertas()).isEqualTo(1);
                    assertThat(e.porAportar()).isEqualByComparingTo("500.00");
                    assertThat(e.moneda()).isEqualTo("BOB");
                });
    }

    @Test
    @DisplayName("cuadre · lo que falta de una cuota pagada en parte, y el recargo, tambien se deben: 500 + 200 + 25")
    void loQueFaltaDeUnaParcial() {
        Caso c = caso();
        UUID parcial = otra(c, "PAGADO_PARCIAL", 10);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET monto_pagado = 100.00 WHERE id = ?", parcial);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET tipo = 'RECARGO_MORA', monto_esperado = 25.00 WHERE id = ?",
                otra(c, "PENDIENTE", 10));

        assertThat(estados.delUsuario(c.primera().participanteId(), como(c.usuario())))
                .hasValueSatisfying(e -> {
                    assertThat(e.obligacionesAbiertas()).isEqualTo(3);
                    assertThat(e.porAportar()).isEqualByComparingTo("725.00");
                });
    }

    @Test
    @DisplayName(
            "Dada una cuota de Bs 500 con Bs 200 pagados · Cuando otro servicio pregunta cuánto le falta aportar a esa persona · Entonces la respuesta es Bs 300, y no figura como deuda vencida")
    void loQueFaltaDeUnaCuotaAMedias() {
        Caso c = caso();
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO_PARCIAL', monto_pagado = 200.00 WHERE participante_id = ?",
                c.primera().participanteId());

        assertThat(estados.delUsuario(c.primera().participanteId(), como(c.usuario())))
                .hasValueSatisfying(e -> {
                    assertThat(e.totalAportado()).isEqualByComparingTo("200.00");
                    assertThat(e.porAportar()).isEqualByComparingTo("300.00");
                    assertThat(e.deudaVigente()).isEqualByComparingTo("0.00");
                    assertThat(e.obligacionesAbiertas()).isEqualTo(1);
                });
    }

    @Test
    @DisplayName(
            "Dado un pago mandado que todavía no se debitó · Cuando otro servicio pregunta cómo viene esa persona · Entonces dice que hay uno en proceso, y resuelto deja de decirlo")
    void pagoSinDebitar() {
        Caso c = caso();
        assertThat(hayPagoEnProceso(c)).isFalse();
        UUID pago = (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          clave_idempotencia)
                VALUES (?, 500.00, 'BOB', 'BILLETERA_MOVIL', 'EN_PROCESO', now(), 'ref-' || gen_random_uuid(),
                        gen_random_uuid()::text)
                RETURNING id
                """,
                c.primera().id());
        assertThat(hayPagoEnProceso(c)).isTrue();

        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_PROCESO', 'CONFIRMADO', 'prueba', now())
                """,
                pago);
        assertThat(hayPagoEnProceso(c)).isFalse();
    }

    private boolean hayPagoEnProceso(Caso c) {
        return estados.delUsuario(c.primera().participanteId(), como(c.usuario()))
                .orElseThrow()
                .pagoEnProceso();
    }

    @Test
    @DisplayName("rls · otra persona no ve nada")
    void elAjeno() {
        Caso c = caso();

        assertThat(estados.delUsuario(c.primera().participanteId(), como(fixtura.usuario())))
                .isEmpty();
    }

    @Test
    @DisplayName("rls · grupos cuenta los morosos con su identidad de servicio; un grupo al dia da cero")
    void morososDelGrupo() {
        Caso enMora = caso();
        otra(enMora, "EN_MORA", -5);
        Caso alDia = caso();
        var servicio = ComoElServicio.operador(como(fixtura.usuario()));
        var enTransaccion = new TransactionTemplate(transaccionesDelServicio);

        Integer conMora = enTransaccion.execute(
                t -> estados.morososDelGrupo(enMora.primera().grupoId(), servicio));
        Integer sinMora = enTransaccion.execute(
                t -> estados.morososDelGrupo(alDia.primera().grupoId(), servicio));

        assertThat(conMora).isEqualTo(1);
        assertThat(sinMora).isZero();
    }
}
