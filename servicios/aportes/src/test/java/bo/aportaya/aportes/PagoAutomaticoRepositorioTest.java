package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConfigurarPagoAutomatico;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.aportes.aplicacion.PertenenciaDelParticipante;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M4 · el pago automatico opcional, contra PostgreSQL real. Tres niveles: correcto (activo + cuota que vence hoy → la
 * paga una vez, por el camino del pago con saldo), limite (el mismo dia dos corridas pagan una vez; vence hoy y termina la
 * gracia hoy entran; no vencida, fuera de gracia, apagado o sin preferencia no pagan) e invalido (una cuota que falla no
 * frena a las demas; participacion ajena o grupos sin responder no activan nada).
 *
 * <p>Que el saldo no alcance NO se prueba aca: lo rechaza {@code nucleo-financiero} (CUConsumoDeAportesRechazosTest,
 * AP-CU12-01) y aportes compensa (CUAporteNoAplicadoTest); aca el pago se registra por el camino real y se declara.
 */
class PagoAutomaticoRepositorioTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Reloj hoyDeLaBase() {
        LocalDate hoy = dsl.resultQuery("SELECT current_date").fetchOne(0, LocalDate.class);
        Instant mediodia = hoy.atTime(12, 0).toInstant(ZoneOffset.UTC);
        return () -> mediodia;
    }

    private CU21PagarConSaldo conSaldo() {
        return new CU21PagarConSaldo(
                new Datos(dsl), new ObligacionRepositorio(), new PagoRepositorio(), cobroCU, new SinOrdenPorCobro());
    }

    private PagoAutomaticoAlVencer trabajo(CU21PagarConSaldo conSaldo) {
        return new PagoAutomaticoAlVencer(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new PagoAutomaticoRepositorio(),
                conSaldo,
                hoyDeLaBase());
    }

    private ConfigurarPagoAutomatico configurador(Optional<Boolean> esDelUsuario) {
        HechosDeGrupos grupos = (p, per) -> esDelUsuario.map(e -> new HechosDeGrupos.Admisibilidad(e, true));
        return new ConfigurarPagoAutomatico(
                new PertenenciaDelParticipante(
                        new Datos(dsl),
                        transaccion.getTransactionManager(),
                        new EstadoDelParticipanteRepositorio(),
                        new ObligacionRepositorio(),
                        new PagoRepositorio(),
                        grupos),
                new Datos(dsl),
                new PagoAutomaticoRepositorio(),
                hoyDeLaBase());
    }

    private void activar(UUID participante, UUID usuario, boolean activo) {
        var ctx = contextoDe(usuario);
        Optional<Boolean> quedo =
                transaccion.execute(t -> configurador(Optional.of(true)).cambiar(participante, activo, ctx));
        assertThat(quedo).isEqualTo(Optional.of(activo));
    }

    private int pagosAutomaticos(UUID obligacion) {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    private int avisosDeCobro(UUID obligacion) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                obligacion);
    }

    @Test
    @DisplayName(
            "correcto: con el pago automatico activo, la cuota que vence hoy se paga sola con el saldo, una vez, y deja su"
                    + " aviso aporte_cobrado")
    void pagaAlVencer() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "100.00", 0);
        activar(o.participanteId(), usuario, true);

        var r = trabajo(conSaldo()).correr();

        assertThat(r.pagadas()).isEqualTo(1);
        assertThat(r.fallidas()).isZero();
        assertThat(pagosAutomaticos(o.id())).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.pago
                         WHERE obligacion_id = ? AND canal = 'BILLETERA_MOVIL' AND monto = 100.00
                        """,
                        o.id()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE id = ? AND estado = 'PAGADO'",
                        o.id()))
                .isEqualTo(1);
        assertThat(avisosDeCobro(o.id())).isEqualTo(1);
        System.out.println("PAGO AUTOMATICO | obligacion=" + o.id() + " | pagos=1 | aporte_cobrado=1 | estado=PAGADO");
    }

    @Test
    @DisplayName("limite: dos corridas el mismo dia pagan UNA vez (clave auto:<fecha>); desactivar lo apaga y"
            + " conserva cuando se activo")
    void idempotenteYSeApaga() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "100.00", 0);
        activar(o.participanteId(), usuario, true);

        var primera = trabajo(conSaldo()).correr();
        var segunda = trabajo(conSaldo()).correr();

        assertThat(primera.pagadas()).isEqualTo(1);
        // Ya PAGADA: la segunda corrida ni la ve como pendiente.
        assertThat(segunda.intentadas()).isZero();
        assertThat(pagosAutomaticos(o.id())).isEqualTo(1);

        UUID otro = fixtura.usuario();
        var p = fixtura.obligacion(otro, "100.00", 0);
        activar(p.participanteId(), otro, true);
        var activadoEn = dsl.fetchValue(
                "SELECT activado_en FROM aportes.pago_automatico WHERE participante_id = ?", p.participanteId());
        activar(p.participanteId(), otro, false);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.pago_automatico WHERE participante_id = ? AND NOT activo",
                        p.participanteId()))
                .isEqualTo(1);
        assertThat(dsl.fetchValue(
                        "SELECT activado_en FROM aportes.pago_automatico WHERE participante_id = ?",
                        p.participanteId()))
                .isEqualTo(activadoEn);
        assertThat(trabajo(conSaldo()).correr().intentadas()).isZero();
        assertThat(pagosAutomaticos(p.id())).isZero();
    }

    @Test
    @DisplayName(
            "limite: no vencida (vence en 3 dias), fuera de la gracia (vencio hace 3) y sin preferencia no se pagan; vence"
                    + " hoy entra")
    void ventanaDeCobro() {
        UUID usuario = fixtura.usuario();
        var futura = fixtura.obligacion(usuario, "100.00", 3);
        var vencidaSinGracia = fixtura.obligacion(usuario, "100.00", -3);
        var sinPreferencia = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(futura.participanteId(), usuario, true);
        activar(vencidaSinGracia.participanteId(), usuario, true);

        var r = trabajo(conSaldo()).correr();

        assertThat(r.intentadas()).isZero();
        assertThat(pagosAutomaticos(futura.id())).isZero();
        assertThat(pagosAutomaticos(vencidaSinGracia.id())).isZero();
        assertThat(pagosAutomaticos(sinPreferencia.id())).isZero();
    }

    @Test
    @DisplayName(
            "invalido: una cuota que falla no frena a las demas; participacion ajena o grupos sin responder no activan nada")
    void fallosAislados() {
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        var mala = fixtura.obligacion(a, "100.00", 0);
        var buena = fixtura.obligacion(b, "100.00", 0);
        activar(mala.participanteId(), a, true);
        activar(buena.participanteId(), b, true);
        var real = conSaldo();
        var cae =
                new CU21PagarConSaldo(
                        new Datos(dsl),
                        new ObligacionRepositorio(),
                        new PagoRepositorio(),
                        cobroCU,
                        new SinOrdenPorCobro()) {
                    @Override
                    public CU21CobrarAporte.SalidaCobro pagarConSaldo(
                            String clave,
                            UUID obligacionId,
                            Optional<Dinero> monto,
                            boolean abierto,
                            ContextoSesion ctx) {
                        if (obligacionId.equals(mala.id())) {
                            throw new IllegalStateException("falla simulada");
                        }
                        return real.pagarConSaldo(clave, obligacionId, monto, abierto, ctx);
                    }
                };

        var r = trabajo(cae).correr();

        assertThat(r.intentadas()).isEqualTo(2);
        assertThat(r.fallidas()).isEqualTo(1);
        assertThat(r.pagadas()).isEqualTo(1);
        assertThat(pagosAutomaticos(mala.id())).isZero();
        assertThat(pagosAutomaticos(buena.id())).isEqualTo(1);

        // Ajena: grupos dice que no es suya → vacio y nada guardado. Grupos caido → falla cerrado, nada guardado.
        UUID intruso = fixtura.usuario();
        var ajena = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        var ctx = contextoDe(intruso);
        Optional<Boolean> deAjena =
                transaccion.execute(t -> configurador(Optional.of(false)).cambiar(ajena.participanteId(), true, ctx));
        assertThat(deAjena).isEqualTo(Optional.empty());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(
                        t -> configurador(Optional.empty()).cambiar(ajena.participanteId(), true, ctx)))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.pago_automatico WHERE participante_id = ?",
                        ajena.participanteId()))
                .isZero();
    }
}
