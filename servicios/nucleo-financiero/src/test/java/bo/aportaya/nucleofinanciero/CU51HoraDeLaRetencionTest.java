package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.EntradaDebito;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-51 · gastar una retencion es un solo hecho, con una sola hora. Con dos, un debito de las 23:59:59 y una retencion cerrada a las
 * 00:00:00 dejaban el dia sellado con el importe restado dos veces, y un dia sellado no se corrige.
 */
class CU51HoraDeLaRetencionTest extends BaseDePagoAlAliado {

    /** Que la retencion se cerro en el mismo instante que registra el debito. */
    static void mismaHora(DSLContext dueno, UUID retencionId, UUID transaccionId) {
        var f = dueno.fetchOne(
                """
                SELECT r.liberada_en, m.registrado_en
                  FROM nucleo_financiero.retencion_saldo r
                  JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = r.cuenta_billetera_id
                 WHERE r.id = ? AND r.estado = 'EJECUTADA' AND m.transaccion_id = ? AND m.sentido = 'DEBITO'
                """,
                retencionId,
                transaccionId);
        assertThat(f).isNotNull();
        assertThat(f.get(0, OffsetDateTime.class)).isEqualTo(f.get(1, OffsetDateTime.class));
    }

    @Test
    @DisplayName(
            "cuadre: la compra que se paga a las 23:59:59 cierra su retencion a esa hora, no a la del reloj de despues")
    void compra() {
        Reloj casiMedianoche =
                () -> OffsetDateTime.parse("2026-03-10T23:59:59.999-04:00").toInstant();
        pagoCU = pagoCon(casiMedianoche);

        UUID t = pagar("pago-" + retencion, retencion, publicidad).transaccionId();

        mismaHora(dslFixtura, retencion, t);
    }

    @Test
    @DisplayName("cuadre: la inversion cierra su retencion a la hora del debito")
    void inversion() {
        sistemaFx.custodiaDeInversion("BOB");
        UUID apartado = retenerInversion(usuario, cuenta, "50.00", UUID.randomUUID());

        UUID t = transaccion
                .execute(x -> ejecucionCU.debitarInversion(
                        new EntradaDebito(
                                "hora-" + apartado, apartado, Dinero.de("50.00", Moneda.BOB), Optional.of(usuario)),
                        comoServicio("SERVICIO_INVERSIONES")))
                .transaccionId();

        mismaHora(dslFixtura, apartado, t);
    }
}
