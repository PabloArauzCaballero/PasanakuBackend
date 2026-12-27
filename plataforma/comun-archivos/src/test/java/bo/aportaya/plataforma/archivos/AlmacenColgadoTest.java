package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.PlazosDeSubida;
import java.io.ByteArrayInputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Condicion 127 · con el almacen colgado, guardar corta en su plazo y no retiene al que sube. */
class AlmacenColgadoTest {

    private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    /** Lo que se mide es justo el plazo de 5 s: el limite comun de estas pruebas (5 s) lo cortaria antes, y el arranque del cliente tambien cuenta. */
    @Test
    @Timeout(20)
    @DisplayName("invalido: el almacen acepta la conexion y nunca contesta: guardar falla dentro de su plazo")
    void nuncaContesta() throws Exception {
        try (var mudo = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            var almacen =
                    new AlmacenS3Adaptador("http://127.0.0.1:" + mudo.getLocalPort(), "prueba", "sintetica", "prueba");
            long desde = System.nanoTime();
            assertThatThrownBy(() -> almacen.guardar(
                            new ContenidoEntrante(new ByteArrayInputStream(PDF), PDF.length, "hoja.pdf"),
                            AmbitoArchivo.COMPROBANTE,
                            new DestinoDeObjeto("grupo", "comprobante")))
                    .isInstanceOf(ErrorDeDominio.class);
            assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(PlazosDeSubida.GUARDADO.plusSeconds(1));
        }
    }
}
