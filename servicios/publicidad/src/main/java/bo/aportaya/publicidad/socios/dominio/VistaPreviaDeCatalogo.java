package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * CU-144 paso 3 · la vista previa de una carga, sin base ni almacen: el formato REAL de la planilla (CSV o XLSX por sus
 * primeros bytes), sus filas leidas, las imagenes del ZIP con su tipo real (JPEG, PNG o WebP; > 5 MB o de otro tipo →
 * IMAGEN_NO_ADMITIDA en su celda) y los errores de cada celda ({@link ValidadorDeFila}). Lo que no sigue la plantilla
 * sale como {@link PlanillaDeCatalogo.PlanillaInvalida} (422 AP-CU144-01 arriba). Topes contra la bomba ZIP.
 */
public final class VistaPreviaDeCatalogo {

    static final int IMAGEN_MAXIMA = 5 * 1024 * 1024;
    static final long IMAGENES_DESCOMPRIMIDAS_MAXIMO = 200L * 1024 * 1024;
    private static final Set<String> IMAGENES =
            Set.of(TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG, TipoRealDeArchivo.WEBP);

    private VistaPreviaDeCatalogo() {}

    /** {@code tipos}: nombre dentro del ZIP → tipo real, o null si no es una imagen admitida. */
    public record Preparada(
            String formato, List<Fila> filas, int conError, Map<String, byte[]> imagenes, Map<String, String> tipos) {}

    public static Preparada preparar(byte[] planilla, byte[] zip, Set<String> categorias, LocalDate hoy) {
        String formato = TipoRealDeArchivo.de(planilla)
                .map(t -> TipoRealDeArchivo.ZIP.equals(t) ? "XLSX" : TipoRealDeArchivo.CSV.equals(t) ? "CSV" : null)
                .orElseThrow(() -> new PlanillaDeCatalogo.PlanillaInvalida("La planilla no es CSV ni XLSX."));
        List<Map<String, String>> leidas = PlanillaDeCatalogo.leer(planilla, formato);
        Map<String, byte[]> imagenes = zip == null || zip.length == 0 ? Map.of() : imagenesDelZip(zip);
        Map<String, String> tipos = new HashMap<>();
        imagenes.forEach((n, b) ->
                tipos.put(n, TipoRealDeArchivo.de(b).filter(IMAGENES::contains).orElse(null)));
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

    /** Nombre → bytes de cada imagen del ZIP, con topes por imagen y en total. */
    static Map<String, byte[]> imagenesDelZip(byte[] zip) {
        if (TipoRealDeArchivo.de(zip).filter(TipoRealDeArchivo.ZIP::equals).isEmpty()) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo de imagenes no es un ZIP.");
        }
        Map<String, byte[]> salida = new HashMap<>();
        long total = 0;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                if (e.isDirectory()) {
                    continue;
                }
                String nombre = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                byte[] b;
                try {
                    b = PlanillaDeCatalogo.leerAcotado(in, IMAGEN_MAXIMA);
                } catch (PlanillaDeCatalogo.PlanillaInvalida grande) {
                    salida.put(nombre, new byte[0]); // demasiado grande: IMAGEN_NO_ADMITIDA en su celda
                    continue;
                }
                total += b.length;
                if (total > IMAGENES_DESCOMPRIMIDAS_MAXIMO) {
                    throw new PlanillaDeCatalogo.PlanillaInvalida("El ZIP descomprimido es demasiado grande.");
                }
                salida.put(nombre, b);
            }
        } catch (IOException e) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El ZIP de imagenes no se puede leer.");
        }
        return salida;
    }
}
