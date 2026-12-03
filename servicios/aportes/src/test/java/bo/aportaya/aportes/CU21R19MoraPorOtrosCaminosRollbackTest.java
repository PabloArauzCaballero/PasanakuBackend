package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReversaDePagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R19-07 · nivel invalido: la publicacion del aviso falla DENTRO del movimiento (el outbox de la mora apunta a un esquema
 * que no existe: el {@code INSERT} revienta en Postgres real). Nada puede quedar a medias: ni el movimiento de saldo, ni
 * la mora, ni el rastro, ni la marca de «ya avisada» (que, si sobreviviera, silenciaria el aviso para siempre). El
 * reintento con el outbox sano deja todo y UN aviso.
 */
class CU21R19MoraPorOtrosCaminosRollbackTest extends BaseDeReversaDeAporte {

    private static final String AVISO = "aportes.cuota_en_mora";

    private static MoraDeCuotasVencidas moraQueNoPublica() {
        return new MoraDeCuotasVencidas(
                new MoraAlAbrirRepositorio(),
                new AuditoriaRepositorio(),
                new Outbox("esquema_que_no_existe"),
                consumidos,
                Reloj.delSistema());
    }

    private int marcasDelAviso(UUID obligacion) {
        return contar(
                """
                SELECT count(*)::int FROM aportes.evento_consumido WHERE consumidor = 'aportes.cuota_en_mora.emitido'
                AND id_evento = ?
                """,
                MoraDeCuotasVencidas.claveDelAviso(obligacion));
    }

    private int rastrosDeMora(UUID obligacion) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'obligacion_aporte' AND entidad_id = ?
                AND accion = 'CAMBIO_ESTADO' AND valor_nuevo::text LIKE '%EN_MORA%'
                """,
                obligacion);
    }

    @Test
    @DisplayName(
            "Dada una cuota vencida y PAGADA · Cuando la reversa CU-14 la deja impaga y el aviso no se puede publicar · Entonces se revierte todo (pago ACREDITADO, cuota PAGADO, sin marca, sin rastro, sin aviso) y el reintento sano deja EN_MORA con UN aviso")
    void reversaConPublicacionRotaRevierteTodo() {
        Caso c = pagado("500.00", -10);
        var reverso = reverso(c.obligacion(), "500.00");
        var rota = new CU14RevertirAporte(
                new Datos(dsl),
                new PagoRepositorio(),
                new ReversaDePagoRepositorio(),
                new ObligacionRepositorio(),
                consumidos,
                new AuditoriaRepositorio(),
                new Outbox("aportes"),
                moraQueNoPublica(),
                Reloj.delSistema());

        assertThatThrownBy(() -> transaccion.execute(t -> rota.procesar(reverso)))
                .hasStackTraceContaining("esquema_que_no_existe");

        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(marcasDelAviso(c.obligacion())).isZero();
        assertThat(rastrosDeMora(c.obligacion())).isZero();
        assertThat(eventos(AVISO, c.obligacion())).isZero();
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isZero();

        // El broker reentrega el mismo evento: ahora el outbox esta sano.
        revertir(reverso);

        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");
        assertThat(marcasDelAviso(c.obligacion())).isEqualTo(1);
        assertThat(rastrosDeMora(c.obligacion())).isEqualTo(1);
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una cuota vencida · Cuando un pago parcial la deja EN_MORA y el aviso no se puede publicar · Entonces no queda ni el pago, ni la mora, ni la marca, ni el aviso")
    void parcialConPublicacionRotaRevierteTodo() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        var rota = new CU21CobrarAporte(
                new Datos(dsl),
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                new Outbox("aportes"),
                moraQueNoPublica(),
                Reloj.delSistema());
        var entrada = new EntradaCobro(
                "cob-" + UUID.randomUUID(),
                o.id(),
                bob("200.00"),
                bob("0.00"),
                "BILLETERA_MOVIL",
                "ref-" + UUID.randomUUID(),
                Optional.empty(),
                false,
                true);

        assertThatThrownBy(() -> transaccion.execute(t -> rota.acreditar(entrada, contextoDe(usuario))))
                .hasStackTraceContaining("esquema_que_no_existe");

        assertThat(estadoDe(o.id())).isEqualTo("PENDIENTE");
        assertThat(pagadoDe(o.id())).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", o.id()))
                .isZero();
        assertThat(marcasDelAviso(o.id())).isZero();
        assertThat(rastrosDeMora(o.id())).isZero();
        assertThat(eventos(AVISO, o.id())).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado'
                        AND payload::text LIKE '%' || ? || '%'
                        """,
                        o.id().toString()))
                .isZero();
    }
}
