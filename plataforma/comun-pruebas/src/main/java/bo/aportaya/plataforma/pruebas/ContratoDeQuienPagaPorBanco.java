package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que tiene que cumplir quien manda plata por un {@code BancoPagador} (condicion 175): retiros y entregas implementan esta
 * interfaz y la corren con su base y sus casos de uso reales. El banco es un DOBLE declarado.
 */
public interface ContratoDeQuienPagaPorBanco {

    /** Lo que quedo escrito, leido de la base ya confirmada. */
    record Escrito(boolean enCamino, boolean pagada, boolean rechazada, int salidasDelLibro) {}

    /** Deja una salida lista para mandar y devuelve su clave. */
    UUID unPedido();

    /** Manda lo que esta listo, como lo hace el despacho. */
    void mandar(UUID clave);

    /** Llega un aviso del banco sobre esa clave. */
    void avisan(UUID clave);

    /** Desde OTRA conexion: solo ve lo confirmado. */
    Escrito escrito(UUID clave);

    /** El de esta prueba: uno nuevo cada vez. */
    BancoDeEnsayo banco();

    private void avisanSinRomper(UUID clave) {
        try {
            avisan(clave);
        } catch (ErrorDeNegocio contradiccion) {
            // Una contradiccion se registra y se rechaza: lo que importa es lo que quedo escrito.
        }
    }

    @Test
    @DisplayName("contrato · la salida ya esta guardada y confirmada cuando el banco recibe el pedido")
    default void guardadaAntes() {
        UUID clave = unPedido();
        mandar(clave);

        assertThat(banco().guardadaAlPedir()).containsExactly(true);
    }

    @Test
    @DisplayName("contrato · respuesta perdida: queda en camino, y al insistir va la misma clave y sale una sola vez")
    default void respuestaPerdida() {
        UUID clave = unPedido();
        banco().pierdeLaProxima();
        mandar(clave);
        assertThat(escrito(clave)).isEqualTo(new Escrito(true, false, false, 0));

        mandar(clave);
        banco().termina(clave, true);
        mandar(clave);

        assertThat(banco().pedidas()).containsOnly(clave);
        assertThat(banco().operaciones()).isEqualTo(1);
        assertThat(escrito(clave)).isEqualTo(new Escrito(false, true, false, 1));
    }

    @Test
    @DisplayName("contrato · aviso repetido: la salida se anota una vez")
    default void avisoDuplicado() {
        UUID clave = unPedido();
        mandar(clave);
        banco().termina(clave, true);

        avisan(clave);
        avisan(clave);
        avisan(clave);

        assertThat(escrito(clave)).isEqualTo(new Escrito(false, true, false, 1));
    }

    @Test
    @DisplayName(
            "contrato · aviso fuera de orden: antes de mandarla no cambia nada, y en curso tampoco la da por pagada")
    default void avisoFueraDeOrden() {
        UUID clave = unPedido();
        avisanSinRomper(clave);
        assertThat(escrito(clave)).as("sin mandar").isEqualTo(new Escrito(false, false, false, 0));

        mandar(clave);
        avisan(clave);
        assertThat(escrito(clave)).as("en curso").isEqualTo(new Escrito(true, false, false, 0));

        banco().termina(clave, true);
        avisan(clave);
        assertThat(escrito(clave)).isEqualTo(new Escrito(false, true, false, 1));
    }

    @Test
    @DisplayName("contrato · rechazo tardio: no sale plata; si despues dice que la pago, no se cambia sola")
    default void rechazoTardio() {
        UUID clave = unPedido();
        mandar(clave);
        banco().termina(clave, false);
        avisan(clave);
        assertThat(escrito(clave)).isEqualTo(new Escrito(false, false, true, 0));

        banco().termina(clave, true);
        avisanSinRomper(clave);
        assertThat(escrito(clave)).isEqualTo(new Escrito(false, false, true, 0));
    }

    @Test
    @DisplayName("contrato · un rechazo que llega despues del pago no lo deshace solo")
    default void rechazoDespuesDelPago() {
        UUID clave = unPedido();
        mandar(clave);
        banco().termina(clave, true);
        avisan(clave);

        banco().termina(clave, false);
        avisanSinRomper(clave);

        assertThat(escrito(clave)).isEqualTo(new Escrito(false, true, false, 1));
    }
}
