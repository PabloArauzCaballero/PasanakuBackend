package bo.aportaya.plataforma.pruebas;

import java.util.regex.Pattern;

/**
 * Para las pruebas de "sin datos sensibles": un UUID canonico o un digest hexadecimal (32 o mas caracteres) son
 * identificadores aleatorios que no transportan un puntaje ni un importe, pero cuyos digitos pueden coincidir con uno
 * corto ("512") y volver flaky un {@code doesNotContain} sobre el texto crudo.
 */
public final class IdsAleatorios {

    private static final Pattern ID_ALEATORIO = Pattern.compile(
            "\\b(?:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32,})\\b");

    /** Un instante completo, como lo escribe PostgreSQL en JSON: los segundos y sus fracciones tambien son azar. */
    private static final Pattern INSTANTE =
            Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?(?:Z|[+-]\\d{2}(?::?\\d{2})?)?");

    private IdsAleatorios() {}

    /** El texto con cada id aleatorio reemplazado por {@code <id>}: lo que queda es todo lo que podria traer el dato. */
    public static String neutralizados(String texto) {
        return ID_ALEATORIO.matcher(texto).replaceAll("<id>");
    }

    /**
     * Para una fila entera con su hora: ademas de los ids, cada instante completo pasa a {@code <instante>}. Un importe
     * en cualquier otro campo —texto, numero o un numero pegado a una fecha— se sigue viendo.
     */
    public static String sinIdsNiInstantes(String texto) {
        return INSTANTE.matcher(neutralizados(texto)).replaceAll("<instante>");
    }
}
