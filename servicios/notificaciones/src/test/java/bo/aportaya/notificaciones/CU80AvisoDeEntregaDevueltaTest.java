package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta;
import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta.DesembolsoDevuelto;
import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta.Resultado;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El banco devolvio un cobro: el aviso a la persona, con el catalogo real y el rol de produccion. Datos sinteticos. */
class CU80AvisoDeEntregaDevueltaTest extends BaseDeAvisosDelCiclo {

    private AvisoDeEntregaDevuelta aviso;

    @BeforeEach
    void armarAviso() {
        aviso = new AvisoDeEntregaDevuelta(new Datos(dsl), new NotificacionRepositorio(), despachoCU, "notificaciones");
    }

    private Resultado devolver(UUID evento, UUID orden, UUID usuario, String motivo) {
        return comoServicio(() -> aviso.avisar(
                new DesembolsoDevuelto(
                        evento, orden, Optional.ofNullable(usuario), new BigDecimal("950.00"), "BOB", motivo),
                sistema()));
    }

    private int envios(UUID orden) {
        return contar(
                "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE clave_idempotencia LIKE ?",
                "ENTREGA_DEVUELTA:" + orden + ":%");
    }

    @Test
    @DisplayName(
            "Dado un cobro que el banco devolvió porque la cuenta está cerrada · Cuando notificaciones lo consume · Entonces el beneficiario recibe una sola vez qué corregir y que su plata sigue reservada")
    void queCorregir() {
        UUID usuario = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        UUID evento = UUID.randomUUID();

        assertThat(devolver(evento, orden, usuario, "CUENTA_CERRADA")).isEqualTo(Resultado.AVISADO);
        assertThat(devolver(evento, orden, usuario, "CUENTA_CERRADA")).isEqualTo(Resultado.YA_PROCESADO);
        // El mismo hecho con otro mensaje tampoco avisa dos veces.
        devolver(UUID.randomUUID(), orden, usuario, "CUENTA_CERRADA");

        assertThat(texto(
                        "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "ENTREGA_DEVUELTA:" + orden + ":IN_APP"))
                .isEqualTo(
                        "El banco devolvió 950.00 BOB de tu turno. La cuenta está cerrada: registrá otra cuenta a tu nombre. Tu plata no se perdió: sigue reservada para tu turno.");
        assertThat(envios(orden)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza inventar un destinatario: si entregas no sabe quién cobra, no sale ningún aviso")
    void sinDestinatario() {
        UUID orden = UUID.randomUUID();
        assertThat(devolver(UUID.randomUUID(), orden, null, "OTRO")).isEqualTo(Resultado.SIN_DESTINATARIO);
        assertThat(envios(orden)).isZero();
    }
}
