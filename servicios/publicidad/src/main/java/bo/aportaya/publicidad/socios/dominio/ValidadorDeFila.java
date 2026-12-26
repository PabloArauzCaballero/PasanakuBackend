package bo.aportaya.publicidad.socios.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CU-144 paso 3 · valida CADA celda de una fila contra la plantilla y devuelve sus errores por columna con los codigos
 * de {@code ErrorDeCelda}: OBLIGATORIO, FORMATO, FUERA_DE_RANGO, CATEGORIA_DESCONOCIDA, IMAGEN_FALTANTE,
 * IMAGEN_NO_ADMITIDA, DUPLICADO. El precio es una CADENA decimal con punto y dos cifras ({@code 12.50}); {@code 12,5}
 * es FORMATO. Nunca {@code double}: el precio se lee con {@link BigDecimal} (regla 91.1.1). Sin errores = fila VALIDA.
 */
public final class ValidadorDeFila {

    private static final Pattern PRECIO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");
    private static final Pattern ENTERO = Pattern.compile("^\\d{1,9}$");
    private static final int TITULO_MINIMO = 3; // como en el alta de a uno
    private static final int TITULO_MAXIMO = 120;
    /** Brecha L1-B1: {@code pieza_creativa.texto} es VARCHAR(300) aunque el contrato admita 1000. */
    public static final int TEXTO_MAXIMO = 300;

    private ValidadorDeFila() {}

    public record ErrorDeCelda(String columna, String codigo, String mensaje) {}

    /**
     * @param categoriasActivas codigos de {@code categoria_comercial} activas
     * @param imagenes nombre dentro del ZIP → tipo real ({@code null} si no es JPEG, PNG ni WebP)
     * @param titulosPrevios titulos ya vistos en filas anteriores de la misma planilla (DUPLICADO)
     */
    public static List<ErrorDeCelda> validar(
            Map<String, String> f,
            Set<String> categoriasActivas,
            Map<String, String> imagenes,
            Set<String> titulosPrevios,
            LocalDate hoy) {
        List<ErrorDeCelda> e = new ArrayList<>();
        String titulo = f.get("titulo");
        if (titulo == null) {
            e.add(new ErrorDeCelda("titulo", "OBLIGATORIO", "El titulo es obligatorio."));
        } else if (titulo.length() < TITULO_MINIMO || titulo.length() > TITULO_MAXIMO) {
            e.add(new ErrorDeCelda("titulo", "FUERA_DE_RANGO", "El titulo va de 3 a 120 caracteres."));
        } else if (titulosPrevios.contains(titulo.toLowerCase(java.util.Locale.ROOT))) {
            e.add(new ErrorDeCelda("titulo", "DUPLICADO", "Ese titulo ya esta en otra fila de la planilla."));
        }
        String texto = f.get("texto");
        if (texto != null && texto.length() > TEXTO_MAXIMO) {
            e.add(new ErrorDeCelda("texto", "FUERA_DE_RANGO", "La descripcion tiene mas de 300 caracteres."));
        }
        String precio = f.get("precio");
        if (precio == null) {
            e.add(new ErrorDeCelda("precio", "OBLIGATORIO", "El precio es obligatorio."));
        } else if (!PRECIO.matcher(precio).matches()) {
            e.add(new ErrorDeCelda("precio", "FORMATO", "El precio va con punto y dos decimales, por ejemplo 12.50."));
        } else if (new BigDecimal(precio).signum() <= 0) {
            e.add(new ErrorDeCelda("precio", "FUERA_DE_RANGO", "El precio tiene que ser mayor que cero."));
        }
        String stock = f.get("stock");
        if (stock != null && !ENTERO.matcher(stock).matches()) {
            e.add(new ErrorDeCelda("stock", "FORMATO", "El stock es un numero entero o vacio."));
        }
        String dias = f.get("entregaEstimadaDias");
        if (dias == null) {
            e.add(new ErrorDeCelda("entregaEstimadaDias", "OBLIGATORIO", "Los dias de entrega son obligatorios."));
        } else if (!ENTERO.matcher(dias).matches()) {
            e.add(new ErrorDeCelda("entregaEstimadaDias", "FORMATO", "Los dias de entrega son un numero entero."));
        } else if (Integer.parseInt(dias) < 1 || Integer.parseInt(dias) > 30) {
            e.add(new ErrorDeCelda("entregaEstimadaDias", "FUERA_DE_RANGO", "La entrega va de 1 a 30 dias."));
        }
        String categoria = f.get("categoria");
        if (categoria == null) {
            e.add(new ErrorDeCelda("categoria", "OBLIGATORIO", "La categoria es obligatoria."));
        } else if (!categoriasActivas.contains(categoria)) {
            e.add(new ErrorDeCelda("categoria", "CATEGORIA_DESCONOCIDA", "Esa categoria no existe o no esta activa."));
        }
        String imagen = f.get("imagen");
        if (imagen == null) {
            e.add(new ErrorDeCelda("imagen", "OBLIGATORIO", "La imagen es obligatoria."));
        } else if (!imagenes.containsKey(imagen)) {
            e.add(new ErrorDeCelda("imagen", "IMAGEN_FALTANTE", "Esa imagen no esta en el ZIP."));
        } else if (imagenes.get(imagen) == null) {
            e.add(new ErrorDeCelda("imagen", "IMAGEN_NO_ADMITIDA", "La imagen tiene que ser JPEG, PNG o WebP."));
        }
        String hasta = f.get("vigenteHasta");
        if (hasta != null) {
            try {
                if (!LocalDate.parse(hasta).isAfter(hoy)) {
                    e.add(new ErrorDeCelda("vigenteHasta", "FUERA_DE_RANGO", "La vigencia tiene que ser futura."));
                }
            } catch (DateTimeParseException mal) {
                e.add(new ErrorDeCelda("vigenteHasta", "FORMATO", "La fecha va como AAAA-MM-DD."));
            }
        }
        return List.copyOf(e);
    }
}
