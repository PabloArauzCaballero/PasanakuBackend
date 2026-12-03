package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-58 (pacto v2 aportes→notificaciones) · el aviso «aporte registrado» se arma con el grupo y el periodo que publica
 * aportes. Contra el doble del pacto (regla 65): limite (primer periodo; cobro v1 sin rotulo, que no se avisa). Lo
 * correcto esta en {@code CU80AvisosDelCicloTest} y lo invalido en {@code ConsumidorDeAvisosDelCicloKafkaTest}.
 */
class CU80AvisosConRotuloTest extends BaseDeAvisosDelCiclo {

    @Test
    @DisplayName(
            "rechaza el cobro sin rotulo: Dado un cobro de aportes v1 (sin grupoNombre ni periodoNumero) · Cuando llegan el cobro y su aplicado · Entonces no sale ningun aviso «(sin dato)», y el aplicado no queda reintentandose")
    void unCobroSinRotuloNoSeAvisa() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(UUID.randomUUID(), pago, usuario, "500.00", "APORTE_PERIODICO", null))
                .isEqualTo(Resultado.SIN_AVISO_SIN_ROTULO);
        // La marca del pago quedo: el aplicado no lanza AvisoTodaviaSinPreparar (no va a la cola muerta).
        assertThat(aplicar(UUID.randomUUID(), pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isZero();
        assertThat(enCola(pago)).isZero();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls primer periodo: Dado un cobro con el rotulo del primer periodo · Cuando se aplica · Entonces el aviso dice «período 1»")
    void elPrimerPeriodoSeAvisaConSuNumero() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(
                        UUID.randomUUID(),
                        pago,
                        usuario,
                        "0.01",
                        "APORTE_PERIODICO",
                        new AvisosDelCiclo.Rotulo("Pasanaku de la feria", 1)))
                .isEqualTo(Resultado.PREPARADO);
        aplicar(UUID.randomUUID(), pago);

        assertThat(texto(
                        "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "APORTE_ACREDITADO:" + pago + ":IN_APP"))
                .isEqualTo("Registramos tu aporte de 0.01 BOB al grupo Pasanaku de la feria, período 1. Comprobante "
                        + pago + ".");
    }
}
