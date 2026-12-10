package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Recurso AJENO en CU-154/155/156 contra PostgreSQL real (matriz negativa, H2.S1.M4): quien no pertenece al socio ni
 * a la conversacion recibe la misma respuesta que ante algo inexistente (404, D4) y la base no cambia. Datos SINTETICOS.
 */
class CU155CarpetasAjenasTest extends BaseDelChat {

    @Test
    @DisplayName(
            "rechaza a un extrano al socio: no crea, edita ni borra carpetas ajenas ni mueve la conversacion (404, sin cambios)")
    void carpetasDeUnSocioAjeno() {
        UUID socio = socios.socio("Socio con carpetas", null);
        UUID atencion = usuario();
        miembro(socio, atencion, RolDeSocio.ADMIN, true);
        UUID cliente = usuario();
        UUID conversacion = cu151.iniciar(socio, null, como(cliente)).conversacionId();
        UUID carpeta = cu155.crear(socio, "Pedidos", 0, como(atencion)).carpetaId();
        UUID extrano = usuario();
        int antes = contar("SELECT count(*) FROM conversaciones.carpeta_chat WHERE socio_comercial_id = ?", socio);

        assertThatThrownBy(() -> cu155.crear(socio, "Intrusa", 0, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu155.editar(socio, carpeta, "Robada", null, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu155.borrar(socio, carpeta, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu155.mover(conversacion, carpeta, como(extrano)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);

        assertThat(contar("SELECT count(*) FROM conversaciones.carpeta_chat WHERE socio_comercial_id = ?", socio))
                .as("la carpeta y el conteo no cambiaron")
                .isEqualTo(antes);
        assertThat(cu151.ver(conversacion, como(cliente)).carpetaId()).isNull();
        // Limite: el miembro legitimo SI puede (la negativa no es un 404 para todos).
        assertThat(cu155.editar(socio, carpeta, "Pedidos 2", null, como(atencion))
                        .nombre())
                .isEqualTo("Pedidos 2");
    }

    @Test
    @DisplayName("rechaza a un extrano a la conversacion: no quita la reaccion ni desbloquea (404, sin cambios)")
    void reaccionYBloqueoDeConversacionAjena() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        UUID m = enviarTexto(c, atencion, "hola");
        cu154.reaccionar(c, m, "ME_ENCANTA", como(cliente));
        UUID extrano = usuario();
        long version = contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c);

        assertThatThrownBy(() -> cu154.quitar(c, m, como(extrano))).isInstanceOf(ErroresDelChat.NoEncontrado.class);
        assertThatThrownBy(() -> cu156.desbloquear(c, como(extrano))).isInstanceOf(ErroresDelChat.NoEncontrado.class);

        assertThat(contar("SELECT ultima_version FROM conversaciones.conversacion WHERE id = ?", c))
                .as("ni evento ni version nueva")
                .isEqualTo((int) version);
        assertThat(eventos(c, "REACCION")).isEqualTo(1);
    }
}
