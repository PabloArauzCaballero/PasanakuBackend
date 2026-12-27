package bo.aportaya.plataforma.dominio;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Un archivo que llego y todavia no esta en memoria (condicion 127): se sabe cuanto pesa, y sus bytes se piden recien
 * despues de mirar el permiso y el peso. Leerlo ocupa lugar en {@link CupoDeMemoria#DE_SUBIDAS}.
 *
 * @param corrida el mismo contenido para leerlo de corrido, sin tenerlo entero en memoria; lo cierra quien lo pide
 */
public record ArchivoPorLeer(long bytes, Supplier<byte[]> lectura, Supplier<InputStream> corrida) {

    public ArchivoPorLeer {
        Objects.requireNonNull(lectura, "lectura");
        Objects.requireNonNull(corrida, "corrida");
        if (bytes < 0) {
            throw new IllegalArgumentException("el peso de un archivo ya recibido se conoce");
        }
    }

    public ArchivoPorLeer(long bytes, Supplier<byte[]> lectura) {
        this(bytes, lectura, () -> new ByteArrayInputStream(lectura.get()));
    }

    /** Uno que ya esta en memoria. */
    public static ArchivoPorLeer de(byte[] datos) {
        return new ArchivoPorLeer(datos == null ? 0 : datos.length, () -> datos);
    }

    public boolean vacio() {
        return bytes == 0;
    }

    public boolean pesaMasDe(long tope) {
        return bytes > tope;
    }

    /** Lee y usa el contenido con su lugar reservado; al terminar, lo devuelve. Nunca dentro de una transaccion. */
    public <T> T leer(Function<byte[], T> uso) {
        return CupoDeMemoria.DE_SUBIDAS.con(bytes, () -> uso.apply(lectura.get()));
    }
}
