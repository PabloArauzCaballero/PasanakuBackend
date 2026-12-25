package bo.aportaya.notificaciones.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.Canal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** L11 · Which channels count as REAL: only the adapters that exist (Gmail API, FCM, APNs), and only when configured. */
class ConsultarEstadoDeLaMensajeriaTest {

    @Test
    @DisplayName("Correo por gmail_api (con espacios del .env) y push fcm encendido: los dos canales son reales")
    void correoYPushReales() {
        assertThat(ConsultarEstadoDeLaMensajeria.reales(" gmail_api ", true, " fcm "))
                .containsExactlyInAnyOrder(Canal.CORREO, Canal.PUSH);
    }

    @Test
    @DisplayName("Push por apns encendido cuenta como real igual que fcm")
    void pushPorApns() {
        assertThat(ConsultarEstadoDeLaMensajeria.reales("simulado", true, "apns"))
                .containsExactly(Canal.PUSH);
    }

    @Test
    @DisplayName("Push con proveedor real pero apagado: no es real; no hay que prometer un envio que no sale")
    void pushApagado() {
        assertThat(ConsultarEstadoDeLaMensajeria.reales("simulado", false, "fcm"))
                .isEmpty();
    }

    @Test
    @DisplayName("Proveedor desconocido o ausente: ningun canal real (simulado, otro nombre o null)")
    void desconocidoONulo() {
        assertThat(ConsultarEstadoDeLaMensajeria.reales("smtp", true, "onesignal"))
                .isEmpty();
        assertThat(ConsultarEstadoDeLaMensajeria.reales(null, true, null)).isEmpty();
    }
}
