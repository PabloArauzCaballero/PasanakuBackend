package bo.aportaya.conversaciones.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Un paso TCP hacia la PostgreSQL real que se puede cortar: para el servicio, la base se cayo de verdad (conexion cerrada),
 * sin apagar el contenedor que comparten las demas pruebas.
 */
final class PasoALaBase implements AutoCloseable {

    private final ServerSocket entrada;
    private final String host;
    private final int puerto;
    private final Set<Socket> abiertos = ConcurrentHashMap.newKeySet();
    private final AtomicInteger rechazados = new AtomicInteger();
    private volatile boolean cortado;

    /** @param url la JDBC de la base; {@link #url} devuelve la misma, por este paso */
    PasoALaBase(String url) throws IOException {
        URI destino = URI.create(url.substring("jdbc:".length()));
        host = destino.getHost();
        puerto = destino.getPort();
        entrada = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(this::atender);
    }

    String url(String original) {
        return original.replace(host + ":" + puerto, "127.0.0.1:" + entrada.getLocalPort());
    }

    void cortar() {
        cortado = true;
        abiertos.forEach(PasoALaBase::cerrar);
    }

    void volver() {
        cortado = false;
    }

    /** Cuantas veces se quiso llegar a la base con el paso cortado. */
    int rechazados() {
        return rechazados.get();
    }

    private void atender() {
        while (!entrada.isClosed()) {
            try {
                Socket cliente = entrada.accept();
                if (cortado) {
                    rechazados.incrementAndGet();
                    cerrar(cliente);
                    continue;
                }
                Socket base = new Socket(host, puerto);
                abiertos.add(cliente);
                abiertos.add(base);
                Thread.ofVirtual().start(() -> pasar(cliente, base));
                Thread.ofVirtual().start(() -> pasar(base, cliente));
            } catch (IOException cerrado) {
                if (!entrada.isClosed()) {
                    throw new UncheckedIOException(cerrado);
                }
            }
        }
    }

    private void pasar(Socket de, Socket a) {
        try {
            de.getInputStream().transferTo(a.getOutputStream());
        } catch (IOException corte) {
            // Es el corte que se quiere simular: cada lado lo ve como una conexion cerrada.
        } finally {
            cerrar(de);
            cerrar(a);
            abiertos.remove(de);
            abiertos.remove(a);
        }
    }

    private static void cerrar(Socket s) {
        try {
            s.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() throws IOException {
        entrada.close();
        cortar();
    }
}
