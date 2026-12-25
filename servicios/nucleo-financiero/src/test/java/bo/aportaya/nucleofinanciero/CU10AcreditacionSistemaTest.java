package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaAcreditacion;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaSolicitud;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M2 · la acreditacion con contexto de Sistema (consulta automatica al banco, U2), contra PostgreSQL real.
 *
 * <p>Tres niveles: correcto (el Sistema acredita lo que el banco confirmo), limite (repetir no acredita dos veces) e
 * invalido (una persona ajena, o una confirmacion que no cuadra, no mueven nada).
 */
class CU10AcreditacionSistemaTest extends BaseDeContraAsiento {

    private static final String ESTANDAR = "ESTANDAR";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID billetera() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        return fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);
    }

    private SalidaSolicitud pedir(UUID cuenta, String monto, ContextoSesion ctx) {
        return transaccion.execute(e -> recargaCU.solicitar(
                new SolicitudDeRecarga(
                        "sis-" + UUID.randomUUID(), cuenta, bob(monto), bob("0.00"), "QR", Optional.empty()),
                ctx));
    }

    private SalidaAcreditacion acreditarComo(ContextoSesion ctx, UUID orden, Confirmacion confirmacion) {
        return transaccion.execute(e -> recargaCU.acreditar(orden, confirmacion, ctx));
    }

    private int saldo(UUID cuenta) {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta);
    }

    private int movimientosDeLaOrden(UUID orden) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ? AND tipo = 'RECARGA'",
                orden);
    }

    @Test
    @DisplayName(
            "Dado el actor Sistema y el banco que confirma el pago · Cuando acredita · Entonces la orden queda ACREDITADA, el saldo sube una vez y el asiento cuadra")
    void sistemaAcredita() {
        UUID cuenta = billetera();
        SalidaSolicitud pedida = pedir(cuenta, "250.00", contextoDe(fixtura.titular(cuenta)));
        UUID orden = pedida.ordenRecargaId();

        SalidaAcreditacion salida = acreditarComo(sistema(), orden, ConfirmacionesDePrueba.para(dsl, orden));

        assertThat(salida.saldoDespues()).isEqualTo(bob("250.00"));
        assertThat(saldo(cuenta)).isEqualTo(250);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE id = ? AND estado = 'ACREDITADA'",
                        orden))
                .isEqualTo(1);
        // La transaccion nace sin autor humano (el proceso del Sistema no es una fila de identidad.usuario) y
        // enlazada a su asiento, con debe = haber.
        UUID asiento = (UUID) dsl.fetchOne(
                        "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                        salida.transaccionId())
                .get(0);
        assertThat(asiento).isNotNull();
        assertThat(dsl.fetchOne(
                                "SELECT COALESCE(SUM(debe), 0) - COALESCE(SUM(haber), 0) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                                asiento)
                        .get(0))
                .isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    @DisplayName(
            "Dada una orden que el Sistema ya acreditó · Cuando la confirmación llega otra vez · Entonces AP-CU10-05 y el saldo no sube dos veces")
    void repetirNoAcreditaDosVeces() {
        UUID cuenta = billetera();
        UUID orden =
                pedir(cuenta, "100.00", contextoDe(fixtura.titular(cuenta))).ordenRecargaId();
        Confirmacion confirmacion = ConfirmacionesDePrueba.para(dsl, orden);
        acreditarComo(sistema(), orden, confirmacion);

        assertThatThrownBy(() -> acreditarComo(sistema(), orden, confirmacion))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.getMessage()).contains("ACREDITADA"));

        assertThat(saldo(cuenta)).isEqualTo(100);
        assertThat(movimientosDeLaOrden(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una persona que no es la titular · Cuando intenta acreditar · Entonces se rechaza y el saldo no cambia (el Sistema es la excepción, no cualquiera)")
    void unaPersonaAjenaNoAcredita() {
        UUID cuenta = billetera();
        UUID orden =
                pedir(cuenta, "100.00", contextoDe(fixtura.titular(cuenta))).ordenRecargaId();
        ContextoSesion ajena = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> acreditarComo(ajena, orden, ConfirmacionesDePrueba.para(dsl, orden)))
                .isInstanceOf(RuntimeException.class);

        assertThat(saldo(cuenta)).isZero();
        assertThat(movimientosDeLaOrden(orden)).isZero();
    }

    @Test
    @DisplayName(
            "Dado el Sistema y una confirmación por otro importe · Cuando acredita · Entonces no mueve saldo ni deja asiento")
    void sistemaNoAcreditaUnaConfirmacionQueNoCuadra() {
        UUID cuenta = billetera();
        UUID orden =
                pedir(cuenta, "100.00", contextoDe(fixtura.titular(cuenta))).ordenRecargaId();
        Confirmacion distinta = new Confirmacion(
                orden,
                UUID.randomUUID(),
                bob("99.99"),
                "CONFIRMADO",
                ConfirmacionesDePrueba.para(dsl, orden).liquidadaEn());

        assertThatThrownBy(() -> acreditarComo(sistema(), orden, distinta)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(saldo(cuenta)).isZero();
        assertThat(movimientosDeLaOrden(orden)).isZero();
    }
}
