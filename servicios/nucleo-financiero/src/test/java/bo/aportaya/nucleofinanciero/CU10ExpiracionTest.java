package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ExpirarRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaSolicitud;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.trabajos.ExpiracionDeRecargas;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S2.M2 · el vencimiento programado de las ordenes de recarga, contra PostgreSQL real. */
class CU10ExpiracionTest extends BaseDeBilletera {

    private final CU10ExpirarRecargas expirarCU = new CU10ExpirarRecargas(
            new Datos(dsl), new OrdenRecargaRepositorio(), new Outbox("nucleo_financiero"), Reloj.delSistema());

    private static final String ESTANDAR = "ESTANDAR";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID billetera() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        return fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);
    }

    private SalidaSolicitud solicitar(UUID cuenta, String monto, ContextoSesion ctx) {
        return transaccion.execute(e -> recargaCU.solicitar(
                new SolicitudDeRecarga(
                        "expira-" + UUID.randomUUID(), cuenta, bob(monto), bob("0.00"), "QR", Optional.empty()),
                ctx));
    }

    private void vencer(UUID orden) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() - interval '1 minute' WHERE id = ?",
                orden);
    }

    private String estado(UUID orden) {
        return (String) dsl.fetchOne("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id = ?", orden)
                .get(0);
    }

    private int eventos(UUID orden) {
        return contar(
                """
                SELECT count(*) FROM nucleo_financiero.evento_dominio
                 WHERE tipo = 'nucleo_financiero.recarga_expirada' AND agregado_id = ?
                """,
                orden);
    }

    private ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "Dada una orden de recarga vencida sin pago · Cuando corre el vencimiento · Entonces pasa a EXPIRADA, publica recarga_expirada con su moneda y no mueve saldo")
    void expiraLaVencida() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(cuenta, "250.00", ctx);
        vencer(pedida.ordenRecargaId());

        int expiradas = transaccion.execute(e -> expirarCU.expirarVencidas(sistema()));

        assertThat(expiradas).isGreaterThanOrEqualTo(1);
        assertThat(estado(pedida.ordenRecargaId())).isEqualTo("EXPIRADA");
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.recarga_expirada' AND agregado_id = ?
                           AND payload->>'moneda' = 'BOB' AND payload->>'monto' LIKE '250.00%'
                        """,
                        pedida.ordenRecargaId()))
                .isEqualTo(1);
        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isZero();
    }

    @Test
    @DisplayName("reintento: la orden con plazo vigente no expira y repetir la corrida no repite el evento")
    void vigenteNoExpiraYRepetirNoDuplica() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud vigente = solicitar(cuenta, "100.00", ctx);
        SalidaSolicitud vencida = solicitar(cuenta, "120.00", ctx);
        vencer(vencida.ordenRecargaId());

        transaccion.execute(e -> expirarCU.expirarVencidas(sistema()));
        int segunda = transaccion.execute(e -> expirarCU.expirarVencidas(sistema()));

        assertThat(estado(vigente.ordenRecargaId())).isEqualTo("PENDIENTE");
        assertThat(estado(vencida.ordenRecargaId())).isEqualTo("EXPIRADA");
        assertThat(segunda).isZero();
        assertThat(eventos(vencida.ordenRecargaId())).isEqualTo(1);
        assertThat(eventos(vigente.ordenRecargaId())).isZero();
    }

    @Test
    @DisplayName("rechaza tocar una orden ya acreditada aunque su plazo haya pasado")
    void acreditadaNoSeToca() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(cuenta, "300.00", ctx);
        transaccion.execute(e -> recargaCU.acreditar(
                pedida.ordenRecargaId(), ConfirmacionesDePrueba.para(dsl, pedida.ordenRecargaId()), ctx));
        vencer(pedida.ordenRecargaId());

        transaccion.execute(e -> expirarCU.expirarVencidas(sistema()));

        assertThat(estado(pedida.ordenRecargaId())).isEqualTo("ACREDITADA");
        assertThat(eventos(pedida.ordenRecargaId())).isZero();
        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isEqualTo(300);
    }

    @Test
    @DisplayName("rechaza el pago que llega a una orden expirada y el saldo no se mueve")
    void pagoTardioNoAcredita() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(cuenta, "180.00", ctx);
        vencer(pedida.ordenRecargaId());
        transaccion.execute(e -> expirarCU.expirarVencidas(sistema()));

        assertThatThrownBy(() -> transaccion.execute(e -> recargaCU.acreditar(
                        pedida.ordenRecargaId(), ConfirmacionesDePrueba.para(dsl, pedida.ordenRecargaId()), ctx)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("EXPIRADA");

        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dada una orden de recarga vencida sin pago · Cuando corre el trabajo programado de expiración · Entonces la orden queda EXPIRADA y se publica un único aviso")
    void elTrabajoExpira() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(cuenta, "90.00", ctx);
        vencer(pedida.ordenRecargaId());

        // El @Transactional de CU10 lo aplica el proxy de Spring; con el caso de uso armado a mano se abre aqui.
        transaccion.execute(e -> {
            new ExpiracionDeRecargas(expirarCU).correr();
            return null;
        });

        assertThat(estado(pedida.ordenRecargaId())).isEqualTo("EXPIRADA");
        assertThat(eventos(pedida.ordenRecargaId())).isEqualTo(1);
    }
}
