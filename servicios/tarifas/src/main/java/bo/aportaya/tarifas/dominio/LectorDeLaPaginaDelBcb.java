package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lee el tipo de cambio oficial de la portada del BCB ({@code https://www.bcb.gob.bo/}), verificado contra la pagina
 * real el 2026-12-09 (evidencia/bcb en {@code docs/trabajo/2026-12-09-dec2-contratos}): una tarjeta
 * {@code <article class="bcb-kpi2-card is-tc-oficial">} con el subtitulo «Bolivianos por dólar estadounidense», un
 * {@code <time datetime="AAAA-MM-DD">} con la fecha de vigencia y un {@code <span class="bcb-tco-num">12,10</span>} con
 * coma decimal. La cotizacion es «cuantos bolivianos vale un dolar»: USD -> BOB.
 *
 * <p>Es estricto a proposito: cualquier cosa que no sea exactamente eso (sin tarjeta, otro par, dos fechas, un valor que
 * no es un decimal simple) es {@link CotizacionOficialNoDisponible}. Si el BCB cambia su pagina, esta clase falla
 * cerrada y alerta; no adivina.
 */
public final class LectorDeLaPaginaDelBcb {

    /** Lo que la pagina dice: la fecha de vigencia y cuantos bolivianos vale un dolar. */
    public record Lectura(LocalDate fecha, BigDecimal bolivianosPorDolar) {}

    private static final Pattern TARJETA = Pattern.compile(
            "<article[^>]*class=\"[^\"]*\\bis-tc-oficial\\b[^\"]*\"[^>]*>(.*?)</article>", Pattern.DOTALL);
    private static final Pattern FECHA = Pattern.compile("<time[^>]*\\bdatetime=\"([^\"]*)\"");
    private static final Pattern VALOR =
            Pattern.compile("<span[^>]*class=\"[^\"]*\\bbcb-tco-num\\b[^\"]*\"[^>]*>([^<]*)</span>");
    private static final Pattern SUBTITULO =
            Pattern.compile("<div[^>]*class=\"[^\"]*\\bbcb-kpi2-sub\\b[^\"]*\"[^>]*>([^<]*)</div>");
    private static final Pattern DECIMAL_SIMPLE = Pattern.compile("\\d{1,4}([.,]\\d{1,6})?");

    private LectorDeLaPaginaDelBcb() {}

    public static Lectura leer(String html) {
        if (html == null || html.isBlank()) {
            throw new CotizacionOficialNoDisponible("la pagina del BCB vino vacia");
        }
        Matcher tarjeta = TARJETA.matcher(html);
        if (!tarjeta.find()) {
            throw new CotizacionOficialNoDisponible("la pagina del BCB no trae la tarjeta del tipo de cambio oficial");
        }
        String cuerpo = tarjeta.group(1);
        if (tarjeta.find()) {
            throw new CotizacionOficialNoDisponible("la pagina del BCB trae mas de una tarjeta de tipo de cambio");
        }
        String subtitulo = unico(SUBTITULO, cuerpo, "el subtitulo del par").trim();
        if (!esBolivianosPorDolar(subtitulo)) {
            throw new CotizacionOficialNoDisponible("la tarjeta del BCB no es «bolivianos por dolar estadounidense»");
        }
        LocalDate fecha = fecha(unico(FECHA, cuerpo, "la fecha de vigencia").trim());
        return new Lectura(fecha, valor(unico(VALOR, cuerpo, "el valor").trim()));
    }

    private static boolean esBolivianosPorDolar(String subtitulo) {
        String normalizado = java.text.Normalizer.normalize(subtitulo, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT)
                .replaceAll("\\s+", " ");
        return normalizado.equals("bolivianos por dolar estadounidense");
    }

    private static String unico(Pattern patron, String texto, String que) {
        List<String> halladas =
                patron.matcher(texto).results().map(m -> m.group(1)).toList();
        if (halladas.size() != 1) {
            throw new CotizacionOficialNoDisponible(
                    "la tarjeta del BCB trae " + halladas.size() + " veces " + que + " y se esperaba 1");
        }
        return halladas.get(0);
    }

    private static LocalDate fecha(String texto) {
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeParseException noEsFecha) {
            throw new CotizacionOficialNoDisponible("la fecha de vigencia del BCB no es AAAA-MM-DD", noEsFecha);
        }
    }

    private static BigDecimal valor(String texto) {
        if (!DECIMAL_SIMPLE.matcher(texto).matches()) {
            throw new CotizacionOficialNoDisponible("el valor del BCB no es un decimal simple");
        }
        BigDecimal tasa = new BigDecimal(texto.replace(',', '.'));
        if (tasa.signum() <= 0) {
            throw new CotizacionOficialNoDisponible("el valor del BCB no es positivo");
        }
        return tasa;
    }
}
