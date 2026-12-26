package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * CU-144 paso 3 · la vista previa de una carga, sin base ni almacen: el formato REAL de la planilla (CSV o XLSX por sus
 * primeros bytes), sus filas leidas, las imagenes del ZIP con su tipo real (JPEG, PNG o WebP; > 5 MB o de otro tipo →
 * IMAGEN_NO_ADMITIDA en su celda) y los errores de cada celda ({@link ValidadorDeFila}). Lo que no sigue la plantilla
 * sale como {@link PlanillaDeCatalogo.PlanillaInvalida} (422 AP-CU144-01 arriba). Topes contra la bomba ZIP.
 */
public final class VistaPreviaDeCatalogo {

    private VistaPreviaDeCatalogo() {}

    public record Preparada(String formato, List<Fila> filas, int conError, ImagenesDelZip imagenes) {}

    /** @param zip abre el ZIP de imagenes desde el principio cada vez, o null si no se mando */
    public static Preparada preparar(
            byte[] planilla, Supplier<InputStream> zip, Set<String> categorias, LocalDate hoy) {
        String formato = TipoRealDeArchivo.de(planilla)
                .map(t -> TipoRealDeArchivo.ZIP.equals(t) ? "XLSX" : TipoRealDeArchivo.CSV.equals(t) ? "CSV" : null)
                .orElseThrow(() -> new PlanillaDeCatalogo.PlanillaInvalida("La planilla no es CSV ni XLSX."));
        List<Map<String, String>> leidas = PlanillaDeCatalogo.leer(planilla, formato);
        var imagenes = ImagenesDelZip.de(zip);
        List<Fila> filas = new ArrayList<>();
        Set<String> titulos = new HashSet<>();
        int conError = 0;
        for (int i = 0; i < leidas.size(); i++) {
            var datos = leidas.get(i);
            var errores = ValidadorDeFila.validar(datos, categorias, imagenes.tipos(), titulos, hoy);
            if (datos.get("titulo") != null) {
                titulos.add(datos.get("titulo").toLowerCase(Locale.ROOT));
            }
            conError += errores.isEmpty() ? 0 : 1;
            filas.add(new Fila(i + 1, errores.isEmpty() ? "VALIDA" : "CON_ERROR", datos, null, errores, null));
        }
        return new Preparada(formato, filas, conError, imagenes);
    }

    /** Lo que puede ocupar una carga ya descomprimida, que no se sabe por lo que pesa el archivo: es lo que se reserva. */
    public static long descomprimidoMaximo(boolean conImagenes) {
        return LibroXlsx.XML_MAXIMO + (conImagenes ? ImagenesDelZip.DESCOMPRIMIDAS_MAXIMO : 0);
    }
}
