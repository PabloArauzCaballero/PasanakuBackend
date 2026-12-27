package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.plataforma.dominio.ImagenSinMetadatos;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * CU-144 paso 3 · la vista previa de una carga, sin base ni almacen: el formato REAL de la planilla (CSV o XLSX por sus
 * primeros bytes), sus filas leidas, las imagenes del ZIP con su tipo real (JPEG, PNG o WebP; > 5 MB o de otro tipo →
 * IMAGEN_NO_ADMITIDA en su celda) y los errores de cada celda ({@link ValidadorDeFila}). Lo que no sigue la plantilla
 * sale como {@link PlanillaDeCatalogo.PlanillaInvalida} (422 AP-CU144-01 arriba). Topes contra la bomba ZIP.
 */
public final class VistaPreviaDeCatalogo {

    static final int IMAGEN_MAXIMA = 5 * 1024 * 1024;
    static final long IMAGENES_DESCOMPRIMIDAS_MAXIMO = 200L * 1024 * 1024;
    static final int ENTRADAS_MAXIMAS = 1000;
    private static final Set<String> IMAGENES =
            Set.of(TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG, TipoRealDeArchivo.WEBP);

    private VistaPreviaDeCatalogo() {}

    /** {@code tipos}: nombre dentro del ZIP → tipo real, o null si no es una imagen admitida. */
    public record Preparada(
            String formato, List<Fila> filas, int conError, Map<String, byte[]> imagenes, Map<String, String> tipos) {

        public boolean hayImagenes() {
            return tipos.values().stream().anyMatch(Objects::nonNull);
        }

        /**
         * El ZIP que se guarda: solo las imagenes admitidas, ya sin metadatos. El que se subio trae la ubicacion de cada foto,
         * y de una que no se pudo abrir no se sabe que lleva.
         */
        public byte[] zipSinRastro() {
            var salida = new ByteArrayOutputStream();
            try (var zip = new ZipOutputStream(salida)) {
                for (var imagen : new TreeMap<>(imagenes).entrySet()) {
                    if (tipos.get(imagen.getKey()) != null) {
                        zip.putNextEntry(new ZipEntry(imagen.getKey()));
                        zip.write(imagen.getValue());
                    }
                }
            } catch (IOException imposible) {
                throw new UncheckedIOException(imposible); // se escribe en memoria
            }
            return salida.toByteArray();
        }
    }

    public static Preparada preparar(byte[] planilla, byte[] zip, Set<String> categorias, LocalDate hoy) {
        String formato = TipoRealDeArchivo.de(planilla)
                .map(t -> TipoRealDeArchivo.ZIP.equals(t) ? "XLSX" : TipoRealDeArchivo.CSV.equals(t) ? "CSV" : null)
                .orElseThrow(() -> new PlanillaDeCatalogo.PlanillaInvalida("La planilla no es CSV ni XLSX."));
        List<Map<String, String>> leidas = PlanillaDeCatalogo.leer(planilla, formato);
        Map<String, byte[]> imagenes = new HashMap<>();
        Map<String, String> tipos = new HashMap<>();
        // Cada imagen se guarda sin sus metadatos (CU-147).
        // La que no se limpia, no se abre o declara demasiados pixeles se rechaza, igual que al subirla de a una.
        (zip == null || zip.length == 0 ? Map.<String, byte[]>of() : imagenesDelZip(zip)).forEach((n, b) -> {
            String tipo = TipoRealDeArchivo.de(b).filter(IMAGENES::contains).orElse(null);
            var limpia = Optional.ofNullable(tipo)
                    .flatMap(t -> ImagenSinMetadatos.de(b, t).filter(i -> MedidasDeImagen.admite(i, t)));
            imagenes.put(n, limpia.orElse(b));
            tipos.put(n, limpia.isPresent() ? tipo : null);
        });
        List<Fila> filas = new ArrayList<>();
        Set<String> titulos = new HashSet<>();
        int conError = 0;
        for (int i = 0; i < leidas.size(); i++) {
            var datos = leidas.get(i);
            var errores = ValidadorDeFila.validar(datos, categorias, tipos, titulos, hoy);
            if (datos.get("titulo") != null) {
                titulos.add(datos.get("titulo").toLowerCase(Locale.ROOT));
            }
            conError += errores.isEmpty() ? 0 : 1;
            filas.add(new Fila(i + 1, errores.isEmpty() ? "VALIDA" : "CON_ERROR", datos, null, errores, null));
        }
        return new Preparada(formato, filas, conError, imagenes, tipos);
    }

    /**
     * Nombre → bytes de cada imagen del ZIP. Todo lo inflado cuenta contra el tope total (tambien lo descartado), con un
     * tope de entradas (R0-641 #2); una imagen de mas de 5 MB queda vacia: IMAGEN_NO_ADMITIDA en su celda.
     */
    static Map<String, byte[]> imagenesDelZip(byte[] zip) {
        if (TipoRealDeArchivo.de(zip).filter(TipoRealDeArchivo.ZIP::equals).isEmpty()) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo de imagenes no es un ZIP.");
        }
        Map<String, byte[]> salida = new HashMap<>();
        ZipAcotado.recorrer(
                zip,
                new ZipAcotado.Topes(IMAGENES_DESCOMPRIMIDAS_MAXIMO, IMAGEN_MAXIMA, ENTRADAS_MAXIMAS),
                e -> true,
                (e, b) -> salida.put(
                        e.getName().substring(e.getName().lastIndexOf('/') + 1), b == null ? new byte[0] : b));
        return salida;
    }
}
