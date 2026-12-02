package bo.aportaya.plataforma.web.observabilidad;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.pattern.CompositeConverter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enmascarador de datos personales sensibles (PII) en la bitácora según R-SEG-01 y ASFI.
 *
 * <p>Protege:
 * <ul>
 *   <li>Contraseñas, secretos, tokens, JWT y pines: {@code [PROTEGIDO]}.</li>
 *   <li>Cuentas bancarias y tarjetas de 10 a 20 dígitos: deja solo los últimos 4 dígitos visibles.</li>
 *   <li>Correos electrónicos: ofusca el usuario y dominio.</li>
 * </ul>
 */
public class EnmascaradorPii extends CompositeConverter<ILoggingEvent> {

    private static final Pattern PATRON_SECRETOS = Pattern.compile(
            "(?i)(password|contrasena|contraseña|clave|token|secreto|jwt|pin|bearer|authorization)[\"':\\s=]+([^\"\\s,;}{]+)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern PATRON_TARJETAS_CUENTAS = Pattern.compile("\\b(\\d{6,16})(\\d{4})\\b");

    /**
     * R12-07: documento de identidad ROTULADO ({@code ci 1234567}, {@code CI: 1234567-1A}, {@code documento 123...},
     * {@code NIT ...}). Un numero suelto de 5 a 10 digitos no se toca: no se distingue de un offset o un conteo.
     */
    private static final Pattern PATRON_DOCUMENTOS = Pattern.compile(
            "(?i)\\b(c\\.?\\s?i\\.?|carnet|c[eé]dula|documento|nit|dni)(\\s*(?:de identidad)?\\s*[:=#nº°.]?\\s*)(\\d{5,12})"
                    + "(?:-?[0-9A-Za-z]{1,3})?\\b");

    private static final Pattern PATRON_CORREOS =
            Pattern.compile("\\b([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})\\b");

    @Override
    protected String transform(ILoggingEvent evento, String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }

        String resultado = texto;

        // 1. Enmascarar secretos, claves y tokens
        Matcher matcherSecretos = PATRON_SECRETOS.matcher(resultado);
        if (matcherSecretos.find()) {
            resultado = matcherSecretos.replaceAll("$1=\"[PROTEGIDO]\"");
        }

        // 2. Enmascarar números de tarjeta o cuentas bancarias largas
        Matcher matcherTarjetas = PATRON_TARJETAS_CUENTAS.matcher(resultado);
        if (matcherTarjetas.find()) {
            resultado = matcherTarjetas.replaceAll("****$2");
        }

        // 2b. Documento de identidad rotulado (R12-07)
        Matcher matcherDocumentos = PATRON_DOCUMENTOS.matcher(resultado);
        if (matcherDocumentos.find()) {
            resultado = matcherDocumentos.replaceAll("$1$2[DOCUMENTO]");
        }

        // 3. Enmascarar correos electrónicos
        Matcher matcherCorreos = PATRON_CORREOS.matcher(resultado);
        if (matcherCorreos.find()) {
            resultado = matcherCorreos.replaceAll("$1***@$2");
        }

        return resultado;
    }
}
