package bo.aportaya.plataforma.archivos;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** Un almacen S3 de mentira: contesta la ubicacion (y el inicio por partes) y nunca la subida. Anota lo que le llega. */
final class AlmacenDeMentira implements AutoCloseable {

    final List<String> pedidos = new CopyOnWriteArrayList<>();
    /** Conexiones que el cliente todavia no cerro: cada una es un pedido vivo. */
    final AtomicInteger abiertas = new AtomicInteger();

    private final ServerSocket servidor;
    private final Duration demoraDeUbicacion;

    AlmacenDeMentira(Duration demoraDeUbicacion) throws IOException {
        this.servidor = new ServerSocket(0, 200, InetAddress.getLoopbackAddress());
        this.demoraDeUbicacion = demoraDeUbicacion;
        hilo(() -> {
            while (!servidor.isClosed()) {
                try {
                    var conexion = servidor.accept();
                    hilo(() -> atender(conexion));
                } catch (IOException alCerrar) {
                    return;
                }
            }
        });
    }

    String url() {
        return "http://127.0.0.1:" + servidor.getLocalPort();
    }

    long subidas() {
        return pedidos.stream().filter(p -> p.startsWith("PUT")).count();
    }

    private void atender(Socket conexion) {
        abiertas.incrementAndGet();
        try (conexion) {
            InputStream entrada = conexion.getInputStream();
            var linea = new StringBuilder();
            for (int c = entrada.read(); c >= 0 && c != '\r'; c = entrada.read()) {
                linea.append((char) c);
            }
            String pedido = linea.toString();
            pedidos.add(pedido);
            if (pedido.contains("?location")) {
                if (cerroMientrasEsperaba(conexion, demoraDeUbicacion)) {
                    return;
                }
                contestar(conexion, "<LocationConstraint xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\"/>");
            } else if (pedido.startsWith("POST") && pedido.contains("?uploads")) {
                contestar(
                        conexion,
                        "<InitiateMultipartUploadResult><Bucket>prueba</Bucket><Key>k</Key>"
                                + "<UploadId>sintetico</UploadId></InitiateMultipartUploadResult>");
            }
            entrada.transferTo(java.io.OutputStream.nullOutputStream()); // hasta que el cliente cierre
        } catch (IOException cortada) {
            // El cliente corto: es lo que se espera.
        } finally {
            abiertas.decrementAndGet();
        }
    }

    /** Demora sin dejar de escuchar: si el cliente cierra antes, la conexion deja de contarse como viva. */
    private static boolean cerroMientrasEsperaba(Socket conexion, Duration demora) throws IOException {
        long hasta = System.nanoTime() + demora.toNanos();
        var basura = new byte[1024];
        while (System.nanoTime() < hasta) {
            conexion.setSoTimeout((int)
                    Math.max(1, Duration.ofNanos(hasta - System.nanoTime()).toMillis()));
            try {
                if (conexion.getInputStream().read(basura) < 0) {
                    return true;
                }
            } catch (SocketTimeoutException cumplida) {
                break;
            }
        }
        conexion.setSoTimeout(0);
        return false;
    }

    private static void contestar(Socket conexion, String cuerpo) throws IOException {
        conexion.getOutputStream()
                .write(("HTTP/1.1 200 OK\r\nContent-Type: application/xml\r\nConnection: close\r\nContent-Length: "
                                + cuerpo.length() + "\r\n\r\n" + cuerpo)
                        .getBytes(StandardCharsets.US_ASCII));
        conexion.shutdownOutput();
    }

    private static void hilo(Runnable trabajo) {
        var hilo = new Thread(trabajo);
        hilo.setDaemon(true);
        hilo.start();
    }

    @Override
    public void close() throws IOException {
        servidor.close();
    }
}
