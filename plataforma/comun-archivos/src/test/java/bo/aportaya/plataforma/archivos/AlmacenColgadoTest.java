package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.PlazosDeSubida;
import java.io.ByteArrayInputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Condicion 127 · con el almacen colgado, guardar corta en su plazo y no retiene al que sube. */
class AlmacenColgadoTest {

    private static final byte[] PDF = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    /** Lo que se mide es justo el plazo de 5 s: el limite comun de estas pruebas (5 s) lo cortaria antes, y el arranque del cliente tambien cuenta. */
    @Test
    @Timeout(20)
    @DisplayName("invalido: el almacen acepta la conexion y nunca contesta: guardar falla dentro de su plazo")
    void nuncaContesta() throws Exception {
        try (var mudo = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            tardaMenosQueElPlazo(mudo);
        }
    }

    /** El primer guardado de un proceso son dos pedidos (ubicacion del bucket y subida): el plazo es de los dos juntos. */
    @Test
    @Timeout(20)
    @DisplayName("limite: contesta tarde la ubicacion y nunca la subida: el plazo es uno solo para todo el guardado")
    void elPlazoEsDeTodoElGuardado() throws Exception {
        try (var lento = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            var hilo = new Thread(() -> contestarSoloLaUbicacion(lento, PlazosDeSubida.GUARDADO.minusSeconds(2)));
            hilo.setDaemon(true);
            hilo.start();
            tardaMenosQueElPlazo(lento);
        }
    }

    private static void tardaMenosQueElPlazo(ServerSocket servidor) {
        var almacen =
                new AlmacenS3Adaptador("http://127.0.0.1:" + servidor.getLocalPort(), "prueba", "sintetica", "prueba");
        long desde = System.nanoTime();
        assertThatThrownBy(() -> almacen.guardar(
                        new ContenidoEntrante(new ByteArrayInputStream(PDF), PDF.length, "hoja.pdf"),
                        AmbitoArchivo.COMPROBANTE,
                        new DestinoDeObjeto("grupo", "comprobante")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(PlazosDeSubida.GUARDADO.plusSeconds(1));
    }

    private static void contestarSoloLaUbicacion(ServerSocket servidor, Duration demora) {
        var abiertos = new ArrayList<Socket>();
        String cuerpo = "<LocationConstraint xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\"></LocationConstraint>";
        try {
            while (true) {
                var conexion = servidor.accept();
                abiertos.add(conexion);
                var pedido = new byte[4096];
                int leidos = conexion.getInputStream().read(pedido);
                if (leidos > 0 && new String(pedido, 0, leidos, StandardCharsets.US_ASCII).contains("?location")) {
                    Thread.sleep(demora.toMillis());
                    conexion.getOutputStream()
                            .write(("HTTP/1.1 200 OK\r\nContent-Type: application/xml\r\nConnection: close\r\n"
                                            + "Content-Length: " + cuerpo.length() + "\r\n\r\n" + cuerpo)
                                    .getBytes(StandardCharsets.US_ASCII));
                    conexion.getOutputStream().flush();
                }
            }
        } catch (Exception alCerrar) {
            // El servidor de la prueba se cerro.
        }
    }
}
