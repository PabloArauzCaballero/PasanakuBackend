package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.plataforma.dominio.ImagenSinMetadatos;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * CU-144 · las imagenes del ZIP, de a UNA en memoria (condicion 127): el archivo se vuelve a recorrer cada vez que hacen
 * falta. Cada una sale sin sus metadatos (CU-147); la que no se limpia, no se abre, declara demasiados pixeles o pasa de
 * 5 MB no se admite, igual que al subirla de a una. De dos con el mismo nombre vale la ultima.
 */
public final class ImagenesDelZip {

    static final int IMAGEN_MAXIMA = 5 * 1024 * 1024;
    /** Todas las imagenes juntas: el ZIP admite 50 MB y una foto ya viene comprimida, asi que casi no crece. */
    static final long DESCOMPRIMIDAS_MAXIMO = 60L * 1024 * 1024;

    static final int ENTRADAS_MAXIMAS = 1000;
    private static final Set<String> ADMITIDAS =
            Set.of(TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG, TipoRealDeArchivo.WEBP);

    private final Supplier<InputStream> zip;
    private final Map<String, String> tipos = new HashMap<>();
    private final Map<String, Integer> cual = new HashMap<>();

    private ImagenesDelZip(Supplier<InputStream> zip) {
        this.zip = zip;
    }

    /** Las mira todas, sin guardar ninguna. {@code zip} null: no se mando un ZIP. */
    static ImagenesDelZip de(Supplier<InputStream> zip) {
        var imagenes = new ImagenesDelZip(zip);
        if (zip != null) {
            imagenes.recorrer((lugar, nombre, datos) -> {
                imagenes.cual.put(nombre, lugar);
                imagenes.tipos.put(
                        nombre,
                        limpia(datos).isPresent() ? TipoRealDeArchivo.de(datos).orElseThrow() : null);
            });
        }
        return imagenes;
    }

    /** Nombre dentro del ZIP → tipo real, o null si no es una imagen admitida. */
    public Map<String, String> tipos() {
        return tipos;
    }

    public boolean hayAdmitidas() {
        return tipos.values().stream().anyMatch(Objects::nonNull);
    }

    /** Entrega cada imagen admitida, ya limpia, con su nombre. */
    public void cadaUna(BiConsumer<String, byte[]> tomar) {
        recorrer((lugar, nombre, datos) -> {
            if (tipos.get(nombre) != null && cual.get(nombre) == lugar) {
                tomar.accept(nombre, limpia(datos).orElseThrow());
            }
        });
    }

    /**
     * El ZIP que se guarda: solo las admitidas, ya sin metadatos. El que se subio trae la ubicacion de cada foto, y de una
     * que no se pudo abrir no se sabe que lleva.
     */
    public void escribirZip(OutputStream salida) throws IOException {
        try (var limpio = new ZipOutputStream(salida)) {
            cadaUna((nombre, datos) -> {
                try {
                    limpio.putNextEntry(new ZipEntry(nombre));
                    limpio.write(datos);
                } catch (IOException corte) {
                    throw new UncheckedIOException(corte);
                }
            });
        }
    }

    private static Optional<byte[]> limpia(byte[] datos) {
        return TipoRealDeArchivo.de(datos).filter(ADMITIDAS::contains).flatMap(t -> ImagenSinMetadatos.de(datos, t)
                .filter(i -> MedidasDeImagen.admite(i, t)));
    }

    @FunctionalInterface
    private interface Entrada {
        void tomar(int lugar, String nombre, byte[] datos);
    }

    /**
     * Todo lo inflado cuenta contra el tope total (tambien lo descartado), con un tope de entradas (R0-641 #2); una imagen
     * que pasa su tope llega vacia.
     */
    private void recorrer(Entrada tomar) {
        try (var entrada = new BufferedInputStream(zip.get(), 64 * 1024)) {
            entrada.mark(4);
            byte[] comienzo = entrada.readNBytes(4);
            entrada.reset();
            if (TipoRealDeArchivo.de(comienzo)
                    .filter(TipoRealDeArchivo.ZIP::equals)
                    .isEmpty()) {
                throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo de imagenes no es un ZIP.");
            }
            var lugar = new AtomicInteger();
            ZipAcotado.recorrer(
                    entrada,
                    new ZipAcotado.Topes(DESCOMPRIMIDAS_MAXIMO, IMAGEN_MAXIMA, ENTRADAS_MAXIMAS),
                    e -> true,
                    (e, b) -> tomar.tomar(
                            lugar.getAndIncrement(),
                            e.getName().substring(e.getName().lastIndexOf('/') + 1),
                            b == null ? new byte[0] : b));
        } catch (IOException ilegible) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El ZIP no se puede leer.");
        }
    }
}
