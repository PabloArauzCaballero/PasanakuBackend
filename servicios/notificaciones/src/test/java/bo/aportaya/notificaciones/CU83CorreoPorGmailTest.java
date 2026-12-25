package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.SalidaLote;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.correo.ContenidoDelEnvio;
import bo.aportaya.notificaciones.infraestructura.correo.CorreoPorGmail;
import bo.aportaya.notificaciones.infraestructura.correo.EnrutadorDeCorreo;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L4 · CU-83 end to end with the REAL e-mail chain: a CORREO envio in {@code cola_envio} (real PostgreSQL), routed to
 * {@code CORREO_GMAIL_API} by {@link ProveedorRepositorio} with the environment switch, read by
 * {@link ContenidoDelEnvio} and sent by {@link CorreoPorGmail} to a local HTTP DOUBLE of Gmail (rule 65: no real
 * credentials here). Correct, boundary (switch off; other channel) and invalid (Gmail down, then retried with the same
 * Message-ID). Synthetic data only.
 */
class CU83CorreoPorGmailTest extends BaseDeCorreoPorGmail {

    @Test
    @DisplayName(
            "Dado un envio CORREO con proveedor Gmail configurado · Cuando se despacha · Entonces queda ENVIADO con el id de Gmail, el asunto y el contenido de la plantilla")
    void correcto() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        UUID envio = envioEnCola("CORREO", gmail, "Se inició sesión en tu cuenta. Si no fuiste vos, avisanos.");

        SalidaLote salida = despachar(lote(true));

        assertThat(salida.detalle()).singleElement().satisfies(d -> {
            assertThat(d.proveedorCodigo()).isEqualTo(EnrutadorDeCorreo.PROVEEDOR);
            assertThat(d.estado()).isEqualTo("ENVIADO");
        });
        assertThat(mensajes).singleElement().satisfies(mime -> {
            assertThat(mime).contains("To: " + DESTINO + "\r\n");
            assertThat(asunto(mime)).isEqualTo("Aviso de AportaYa — seguridad");
            assertThat(cuerpo(mime)).isEqualTo("Se inició sesión en tu cuenta. Si no fuiste vos, avisanos.");
        });
        assertThat(dsl.fetchOne(
                                "SELECT estado || '|' || id_mensaje_proveedor FROM notificaciones.envio_notificacion WHERE id = ?",
                                envio)
                        .get(0, String.class))
                .isEqualTo("ENVIADO|gmail-1");
        assertThat(adaptador.enviados).as("el simulador no lo vio").isEmpty();
    }

    @Test
    @DisplayName(
            "Dado el proveedor de correo simulado · Cuando se intenta enrutar por la fila Gmail · Entonces queda en cola muerta SIN_PROVEEDOR_PARA_CANAL y Gmail no recibe nada")
    void sinLaVariableNoEnruta() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        envioEnCola("CORREO", gmail, "hola");

        SalidaLote salida = despachar(lote(false));

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("COLA_MUERTA"));
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado Gmail configurado y un envio IN_APP · Cuando se despacha · Entonces usa el adaptador anterior sin llamar a Gmail")
    void otroCanalNoTocaGmail() {
        UUID bandeja = fixtura.proveedor("BANDEJA_PRUEBA", "IN_APP", 1, GRATIS, 100, true);
        envioEnCola("IN_APP", bandeja, "hola");

        SalidaLote salida = despachar(lote(true));

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));
        assertThat(adaptador.enviados).singleElement().satisfies(e -> assertThat(e)
                .startsWith("BANDEJA_PRUEBA:"));
        assertThat(mensajes).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un rechazo 503 de Gmail · Cuando se reintenta el envio · Entonces conserva el mismo Message-ID y supera PROVEEDOR_NO_DISPONIBLE")
    void gmailCaidoYReintento() {
        UUID gmail = fixtura.proveedor(EnrutadorDeCorreo.PROVEEDOR, "CORREO", 4, GRATIS, 100, false);
        UUID envio = envioEnCola("CORREO", gmail, "hola");
        CU83DespacharLote lote = lote(true);

        estadoDelEnvio = 503;
        assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("EN_COLA"));
        assertThat(dsl.fetchOne(
                                "SELECT estado || '|' || codigo_error FROM notificaciones.envio_notificacion WHERE id = ?",
                                envio)
                        .get(0, String.class))
                .isEqualTo("PENDIENTE|PROVEEDOR_NO_DISPONIBLE");

        // The backoff moved it to the future; bring it back to now to exercise the retry.
        dslFixtura.execute(
                "UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute', bloqueada_hasta = NULL WHERE envio_id = ?",
                envio);
        estadoDelEnvio = 200;
        assertThat(despachar(lote).detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("ENVIADO"));

        assertThat(mensajes).hasSize(2);
        assertThat(idDelMensaje(mensajes.get(0))).isEqualTo(idDelMensaje(mensajes.get(1)));
    }
}
