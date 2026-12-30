package bo.aportaya.erp.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * El archivo del banco de la empresa. Formato PROPIO (no el de ningun banco, que no esta definido): texto separado por
 * {@code ;} con la cabecera {@value #CABECERA}, fechas {@code AAAA-MM-DD}, punto decimal y en cada linea un ingreso O un
 * egreso mayor que cero. Los errores dicen el numero de linea, nunca su contenido.
 */
public final class ExtractoDeBanco {

    public static final String CABECERA = "fecha;referencia;descripcion;ingreso;egreso";
    public static final int TOPE_DE_LINEAS = 2000;
    private static final Pattern IMPORTE = Pattern.compile("^\\d{1,11}(\\.\\d{1,2})?$");

    public record Linea(
            int orden, LocalDate fecha, String referencia, String descripcion, String sentido, BigDecimal monto) {}

    public static List<Linea> leer(String contenido) {
        var filas = contenido.replace("\uFEFF", "").strip().split("\\R");
        if (!CABECERA.equals(filas[0].strip())) {
            throw malFormado("La primera linea tiene que ser: " + CABECERA);
        }
        if (filas.length < 2 || filas.length - 1 > TOPE_DE_LINEAS) {
            throw malFormado("El archivo lleva entre 1 y " + TOPE_DE_LINEAS + " movimientos.");
        }
        List<Linea> lineas = new ArrayList<>();
        for (int i = 1; i < filas.length; i++) {
            lineas.add(linea(i, filas[i].split(";", -1)));
        }
        return lineas;
    }

    private static Linea linea(int orden, String[] campo) {
        if (campo.length != 5) {
            throw enLinea(orden, "lleva cinco columnas");
        }
        var ingreso = campo[3].strip();
        var egreso = campo[4].strip();
        if (ingreso.isEmpty() == egreso.isEmpty()) {
            throw enLinea(orden, "lleva un ingreso o un egreso, uno solo");
        }
        var texto = ingreso.isEmpty() ? egreso : ingreso;
        if (!IMPORTE.matcher(texto).matches() || new BigDecimal(texto).signum() <= 0) {
            throw enLinea(orden, "tiene un importe que no se entiende");
        }
        var referencia = campo[1].strip();
        var descripcion = campo[2].strip();
        if (referencia.length() > 40 || descripcion.isEmpty() || descripcion.length() > 160) {
            throw enLinea(orden, "lleva descripcion (hasta 160) y referencia de hasta 40");
        }
        try {
            return new Linea(
                    orden,
                    LocalDate.parse(campo[0].strip()),
                    referencia.isEmpty() ? null : referencia,
                    descripcion,
                    ingreso.isEmpty() ? "EGRESO" : "INGRESO",
                    new BigDecimal(texto).setScale(2));
        } catch (DateTimeParseException noEsFecha) {
            throw enLinea(orden, "tiene una fecha que no es AAAA-MM-DD");
        }
    }

    private static ErrorDeNegocio enLinea(int orden, String motivo) {
        return malFormado("El movimiento " + orden + " " + motivo + ".");
    }

    private static ErrorDeNegocio malFormado(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(106, 8), motivo);
    }

    private ExtractoDeBanco() {}
}
