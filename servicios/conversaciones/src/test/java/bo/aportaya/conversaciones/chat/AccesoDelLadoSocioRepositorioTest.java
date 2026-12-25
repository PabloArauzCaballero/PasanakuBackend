package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La autorizacion POR OBJETO del lado SOCIO (AccesoPorBase, D14) contra PostgreSQL real, la que queda en pie cuando
 * la guardia de ruta deja pasar a PORTAL_SOCIO: la guardia (LadoSocioPermisoWebTest) abre la puerta de la ruta, esta
 * decide sobre CADA conversacion. Datos SINTETICOS.
 */
class AccesoDelLadoSocioRepositorioTest extends BaseDelChat {

    private UUID conversacionDe(UUID cliente, UUID socio) {
        return cu151.iniciar(socio, null, como(cliente)).conversacionId();
    }

    @Test
    @DisplayName("miembro ADMIN del socio envia del lado SOCIO y el mensaje queda con lado SOCIO")
    void adminEnvia() {
        UUID cliente = usuario();
        UUID admin = usuario();
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        miembro(socio, admin, RolDeSocio.ADMIN, true);
        UUID conversacion = conversacionDe(cliente, socio);

        var enviado = cu152.enviarComo(conversacion, texto("hola desde el socio"), como(admin));

        assertThat(enviado.lado()).isEqualTo(Lado.SOCIO);
        assertThat(acceso.ladoDe(admin, conversacion)).contains(Lado.SOCIO);
    }

    @Test
    @DisplayName("miembro de OTRO socio, miembro VENTAS, miembro inactivo y sin membresia reciben 404 al enviar")
    void quienNoAtiendeRecibe404() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID otroSocio = socios.socio("Otro socio", "https://cdn.ejemplo.invalid/otro.png");
        UUID deOtro = usuario();
        UUID ventas = usuario();
        UUID inactivo = usuario();
        UUID sinMembresia = usuario();
        miembro(otroSocio, deOtro, RolDeSocio.ADMIN, true);
        miembro(socio, ventas, RolDeSocio.VENTAS, true);
        miembro(socio, inactivo, RolDeSocio.ADMIN, false);
        UUID conversacion = conversacionDe(cliente, socio);

        for (UUID actor : new UUID[] {deOtro, ventas, inactivo, sinMembresia}) {
            assertThatThrownBy(() -> cu152.enviarComo(conversacion, texto("intruso"), como(actor)))
                    .isInstanceOf(ErroresDelChat.NoEncontrado.class);
            assertThatThrownBy(() -> cu151.ver(conversacion, como(actor)))
                    .isInstanceOf(ErroresDelChat.NoEncontrado.class);
            assertThat(acceso.ladoDe(actor, conversacion)).isEmpty();
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .as("ningun intruso dejo un mensaje")
                .isZero();
    }

    @Test
    @DisplayName("la bandeja y las carpetas de un socio ajeno o de VENTAS dan 404; el cliente tampoco las ve")
    void bandejaYCarpetasPorObjeto() {
        UUID cliente = usuario();
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID ventas = usuario();
        UUID deOtro = usuario();
        miembro(socio, ventas, RolDeSocio.VENTAS, true);
        miembro(socios.socio("Otro socio", "https://cdn.ejemplo.invalid/otro.png"), deOtro, RolDeSocio.ADMIN, true);

        for (UUID actor : new UUID[] {ventas, deOtro, cliente}) {
            assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 10, null, como(actor)))
                    .isInstanceOf(ErroresDelChat.NoEncontrado.class);
            assertThatThrownBy(() -> cu155.carpetas(socio, como(actor)))
                    .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        }
    }
}
