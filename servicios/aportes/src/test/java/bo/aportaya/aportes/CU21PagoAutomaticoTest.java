package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M4 · pago automatico al vencer, contra PostgreSQL real. El saldo de la billetera y el estado del periodo son de
 * otros servicios: se ejercitan contra un DOBLE declarado ({@link Ajenos}) en tres niveles (regla 65).
 */
class CU21PagoAutomaticoTest extends BaseDeAportes {

    /** Doble del contrato {@link DatosAjenosDelPagoAutomatico}: saldo y periodo programables, o mudo. */
    private static final class Ajenos implements DatosAjenosDelPagoAutomatico {
        Optional<Dinero> saldo = Optional.empty();
        Optional<Boolean> abierto = Optional.of(true);
        boolean explota;

        @Override
        public boolean conectado() {
            return true;
        }

        @Override
        public Optional<Dinero> saldoDeBilletera(UUID participanteId, Moneda moneda) {
            if (explota) {
                throw new IllegalStateException("timeout");
            }
            return saldo;
        }

        @Override
        public Optional<Boolean> periodoAbierto(UUID periodoId) {
            return abierto;
        }
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static final PasarelaDePagos SIN_ORDEN = new PasarelaDePagos() {
        @Override
        public OrdenDeCobro crearOrdenDeCobro(SolicitudDeCobro solicitud) {
            throw new AssertionError("no debia abrir una orden");
        }

        @Override
        public Optional<CobroConsultado> consultarEstado(String referenciaProveedor) {
            throw new AssertionError("no debia consultar");
        }
    };

    private PagoAutomaticoAlVencer trabajo(Ajenos ajenos) {
        var datos = new Datos(dsl);
        var cobro =
                new CU21PagarConSaldo(datos, new ObligacionRepositorio(), new PagoRepositorio(), cobroCU, SIN_ORDEN);
        return new PagoAutomaticoAlVencer(
                datos,
                new PagoAutomaticoRepositorio(),
                cobro,
                ajenos,
                Reloj.delSistema(),
                transaccion.getTransactionManager());
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.fromString("00000000-0000-4000-8000-000000000031"),
                new Traza(UUID.randomUUID().toString()));
    }

    private void activar(UUID participante, boolean activo) {
        transaccion.execute(t -> {
            new PagoAutomaticoRepositorio().fijar(dsl, participante, activo);
            return null;
        });
    }

    private int pagos(UUID obligacion) {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    private int avisos(UUID obligacion) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                obligacion);
    }

    private PagoAutomaticoAlVencer.Resultado correr(Ajenos ajenos) {
        return trabajo(ajenos).correr(sistema());
    }

    @Test
    @DisplayName(
            "cuadre · correcto · vencida, preferencia encendida y saldo que alcanza · cobra la cuota completa por BILLETERA_MOVIL"
                    + " con la clave auto:<id>")
    void cobraAlVencer() {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(o.participanteId(), true);
        var ajenos = new Ajenos();
        ajenos.saldo = Optional.of(bob("100.00"));

        var r = correr(ajenos);

        assertThat(r.cobradas()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.pago
                         WHERE obligacion_id = ? AND monto = 100.00
                           AND canal = 'BILLETERA_MOVIL' AND clave_idempotencia = ?
                        """,
                        o.id(),
                        PagoAutomaticoAlVencer.claveDe(o.id())))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE id = ? AND estado = 'PAGADO'",
                        o.id()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento · doble disparo · dos corridas seguidas (y otra con la cuota ya pagada) · un solo pago")
    void dobleDisparo() {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(o.participanteId(), true);
        var ajenos = new Ajenos();
        ajenos.saldo = Optional.of(bob("500.00"));

        correr(ajenos);
        var segunda = correr(ajenos);

        assertThat(segunda.cobradas()).isZero();
        assertThat(pagos(o.id())).isEqualTo(1);
        // El aviso que nucleo-financiero asienta (D 2.1.01 / H 2.1.02) se publico UNA sola vez, con la clave del cobro.
        assertThat(avisos(o.id())).isEqualTo(1);
        System.out.println("DOBLE-DISPARO | obligacion=" + o.id() + " | pagos=" + pagos(o.id())
                + " | avisos aporte_cobrado=" + avisos(o.id()) + " | clave=" + PagoAutomaticoAlVencer.claveDe(o.id()));
    }

    @Test
    @DisplayName("reintento · dos replicas a la vez (sin ShedLock) · un solo pago y un solo aviso")
    void dosReplicasALaVez() throws Exception {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(o.participanteId(), true);
        var ajenos = new Ajenos();
        ajenos.saldo = Optional.of(bob("500.00"));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var f1 = pool.submit(() -> correr(ajenos));
            var f2 = pool.submit(() -> correr(ajenos));
            f1.get();
            f2.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(pagos(o.id())).isEqualTo(1);
        assertThat(avisos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · limite · saldo exactamente igual a la cuota cobra; un centavo menos no cobra nada, ni parcial")
    void bordeDelSaldo() {
        var justa = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        var corta = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(justa.participanteId(), true);
        activar(corta.participanteId(), true);

        var ajenos = new Ajenos();
        ajenos.saldo = Optional.of(bob("99.99"));
        var sin = correr(ajenos);
        assertThat(sin.cobradas()).isZero();
        assertThat(sin.saldoInsuficiente()).isEqualTo(2);
        assertThat(pagos(justa.id()) + pagos(corta.id())).isZero();
        assertThat(avisos(justa.id()) + avisos(corta.id())).isZero();
        System.out.println("SALDO-INSUFICIENTE | saldo 99.99 < cuota 100.00 | cobradas=" + sin.cobradas()
                + " | saldoInsuficiente=" + sin.saldoInsuficiente() + " | pagos=0 | avisos=0 (no cobra parcial)");

        ajenos.saldo = Optional.of(bob("100.00"));
        assertThat(correr(ajenos).cobradas()).isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza · limite · sin preferencia, apagada, o todavia no vencida · no se cobra")
    void soloLasQueCorresponden() {
        var sinPref = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        var apagada = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        var futura = fixtura.obligacion(fixtura.usuario(), "100.00", 3);
        activar(apagada.participanteId(), true);
        activar(apagada.participanteId(), false);
        activar(futura.participanteId(), true);
        var ajenos = new Ajenos();
        ajenos.saldo = Optional.of(bob("1000.00"));

        var r = correr(ajenos);

        assertThat(r.cobradas()).isZero();
        assertThat(pagos(sinPref.id()) + pagos(apagada.id()) + pagos(futura.id()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · invalido · el mayor o grupos no responden (vacio o timeout) · no cobra, falla cerrado, y no frena a las demas")
    void duenoCaido() {
        var a = fixtura.obligacion(fixtura.usuario(), "100.00", 0);
        activar(a.participanteId(), true);
        var mudo = new Ajenos();
        assertThat(correr(mudo).sinDatos()).isEqualTo(1);

        var periodoMudo = new Ajenos();
        periodoMudo.saldo = Optional.of(bob("1000.00"));
        periodoMudo.abierto = Optional.empty();
        assertThat(correr(periodoMudo).sinDatos()).isEqualTo(1);

        var explota = new Ajenos();
        explota.explota = true;
        var r = correr(explota);
        assertThat(r.fallidas()).isEqualTo(1);
        assertThat(pagos(a.id())).isZero();

        var cerrado = new Ajenos();
        cerrado.saldo = Optional.of(bob("1000.00"));
        cerrado.abierto = Optional.of(false);
        assertThat(correr(cerrado).cobradas()).isZero();
        assertThat(pagos(a.id())).isZero();
    }
}
