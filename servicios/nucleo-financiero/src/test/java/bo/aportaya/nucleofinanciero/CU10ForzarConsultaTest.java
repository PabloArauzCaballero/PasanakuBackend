package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M3 · tesoreria fuerza la consulta al banco: nunca acredita sin la confirmacion del banco.
 *
 * <p>PostgreSQL y casos de uso reales; solo el banco es un doble ({@link ProveedorDeRecargasFalso}). Tres niveles:
 * correcto (el banco confirma y quien fuerza NO es la titular), limite (repetir la consulta de una orden ya acreditada
 * no acredita dos veces) e invalido (el banco no confirma, o confirma otro importe: el saldo no se mueve).
 */
class CU10ForzarConsultaTest extends BaseDeBilletera {

    private UUID cuenta;
    private ContextoSesion titular;
    private ContextoSesion tesoreria;
    private RecargasConProveedor flujo;
    private final ProveedorDeRecargasFalso banco = new ProveedorDeRecargasFalso();

    @BeforeEach
    void preparar() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        UUID usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        titular = contextoDe(usuario);
        tesoreria = operadorDe(fixtura.usuario());
        flujo = FlujosDePrueba.recargas(banco);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private UUID ordenPendiente(String clave, String monto) {
        return flujo.solicitar(
                        new SolicitudDeRecarga(
                                clave,
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        titular)
                .ordenRecargaId();
    }

    private int saldo() {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id=?", cuenta);
    }

    private int creditos() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id=? AND sentido='CREDITO'",
                cuenta);
    }

    @Test
    @DisplayName(
            "Dado el banco que confirmó el pago · Cuando tesorería (que no es la titular) fuerza la consulta · Entonces la orden se acredita una vez")
    void tesoreriaForzaYElBancoConfirma() {
        UUID orden = ordenPendiente("forzar-1", "250.00");
        banco.dice(orden, UUID.randomUUID(), "250.00", "CONFIRMADO");

        var salida = flujo.forzarConsulta(orden, tesoreria);

        assertThat(salida.saldoDespues()).isEqualTo(Dinero.de("250.00", Moneda.BOB));
        assertThat(saldo()).isEqualTo(250);
        assertThat(creditos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden ya acreditada · Cuando tesorería fuerza otra vez la consulta · Entonces responde lo mismo y el saldo no sube dos veces")
    void forzarDosVecesAcreditaUna() {
        UUID orden = ordenPendiente("forzar-2", "100.00");
        banco.dice(orden, UUID.randomUUID(), "100.00", "CONFIRMADO");

        var primera = flujo.forzarConsulta(orden, tesoreria);
        var segunda = flujo.forzarConsulta(orden, tesoreria);

        assertThat(segunda).isEqualTo(primera);
        assertThat(saldo()).isEqualTo(100);
        assertThat(creditos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un banco que todavía no confirma · Cuando tesorería fuerza la consulta · Entonces la orden sigue PENDIENTE y no se acredita nada")
    void sinConfirmacionNoAcredita() {
        UUID orden = ordenPendiente("forzar-3", "100.00");
        banco.dice(orden, UUID.randomUUID(), "100.00", "PENDIENTE");

        assertThatThrownBy(() -> flujo.forzarConsulta(orden, tesoreria)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(saldo()).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE id=? AND estado='PENDIENTE'",
                        orden))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un banco que informa otro importe · Cuando tesorería fuerza la consulta · Entonces se registra la discrepancia y no se acredita")
    void importeDistintoEsDiscrepancia() {
        UUID orden = ordenPendiente("forzar-4", "100.00");
        banco.dice(orden, UUID.randomUUID(), "99.00", "CONFIRMADO");

        assertThatThrownBy(() -> flujo.forzarConsulta(orden, tesoreria)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(saldo()).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id=? AND tipo='MONTO_DISTINTO'",
                        orden))
                .isEqualTo(1);
    }
}
