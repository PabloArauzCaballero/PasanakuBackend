package bo.aportaya.plataforma.documentos;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Cuenta los bytes que pasan y calcula su SHA-256, sin guardarlos. */
final class SalidaMedida extends FilterOutputStream {

    private final MessageDigest resumen;
    private long bytes;

    SalidaMedida(OutputStream salida) {
        super(salida);
        try {
            this.resumen = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no trae SHA-256", e);
        }
    }

    @Override
    public void write(int b) throws IOException {
        out.write(b);
        resumen.update((byte) b);
        bytes++;
    }

    @Override
    public void write(byte[] b, int desde, int cuantos) throws IOException {
        out.write(b, desde, cuantos);
        resumen.update(b, desde, cuantos);
        bytes += cuantos;
    }

    /** No cierra la salida: es de quien la abrio, y hay librerias que cierran lo que se les da. */
    @Override
    public void close() throws IOException {
        flush();
    }

    long bytes() {
        return bytes;
    }

    /** Se llama una vez, al terminar: {@code digest} reinicia el calculo. */
    String huella() {
        return HexFormat.of().formatHex(resumen.digest());
    }
}
