package bo.aportaya.grupos;

import java.util.regex.Pattern;

/**
 * Para las pruebas de "sin datos sensibles": un UUID canonico o un digest hexadecimal (32 o mas caracteres) son
 * identificadores aleatorios que no transportan un puntaje ni un importe, pero cuyos digitos pueden coincidir con uno
 * corto ("512") y volver flaky un {@code doesNotContain} sobre el texto crudo.
 */
final class IdsAleatorios {

    private static final Pattern ID_ALEATORIO = Pattern.compile(
            "\\b(?:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32,})\\b");

    private IdsAleatorios() {}

    /** El texto con cada id aleatorio reemplazado por {@code <id>}: lo que queda es todo lo que podria traer el dato. */
    static String neutralizados(String texto) {
        return ID_ALEATORIO.matcher(texto).replaceAll("<id>");
    }
}
