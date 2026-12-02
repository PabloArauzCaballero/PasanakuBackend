package bo.aportaya.plataforma.web.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.CoreConstants;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * B-41 (R8-09) · las lineas del log de los contenedores salian con un {@code %n} LITERAL pegado al mensaje.
 *
 * <p>Se prueba el patron TAL CUAL esta en {@code logback-spring.xml} (se lee del archivo, no se copia), con el
 * conversor {@code %maskPii} registrado como lo hace el {@code conversionRule} del archivo: si el patron vuelve a
 * romperse, esta prueba lo ve aunque nadie mire los logs.
 */
class PatronDeLogTest {

    private static final Pattern PATRON = Pattern.compile("<pattern>(.*?)</pattern>", Pattern.DOTALL);

    /** Los patrones del archivo real, en el orden en que aparecen (consola, estructurado). */
    private static List<String> patronesDelArchivo() throws IOException {
        try (InputStream xml = PatronDeLogTest.class.getResourceAsStream("/logback-spring.xml")) {
            assertThat(xml).as("logback-spring.xml en el classpath").isNotNull();
            String texto = new String(xml.readAllBytes(), StandardCharsets.UTF_8)
                    // El XML escapa & y comillas; logback ve el texto ya desescapado.
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"");
            Matcher m = PATRON.matcher(texto);
            List<String> patrones = new java.util.ArrayList<>();
            while (m.find()) {
                patrones.add(m.group(1));
            }
            return patrones;
        }
    }

    private static String formatear(String patron, String mensaje) {
        return formatear(patron, mensaje, null);
    }

    private static String formatear(String patron, String mensaje, Throwable error) {
        // El contexto ya inicializado por SLF4J: trae el adaptador de MDC que un LoggerContext nuevo no tiene.
        LoggerContext contexto = (LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory();
        @SuppressWarnings("unchecked")
        Map<String, Supplier<?>> reglas =
                (Map<String, Supplier<?>>) contexto.getObject(CoreConstants.PATTERN_RULE_REGISTRY_FOR_SUPPLIERS);
        if (reglas == null) {
            reglas = new HashMap<>();
            contexto.putObject(CoreConstants.PATTERN_RULE_REGISTRY_FOR_SUPPLIERS, reglas);
        }
        reglas.put("maskPii", EnmascaradorPii::new);
        reglas.put("json", EscapadoJson::new);
        // ${aplicacion} lo sustituye Joran al leer el archivo; aca se hace a mano.
        PatternLayout layout = new PatternLayout();
        layout.setContext(contexto);
        layout.setPattern(patron.replace("${aplicacion}", "prueba"));
        layout.start();
        LoggingEvent evento = new LoggingEvent(
                PatronDeLogTest.class.getName(), contexto.getLogger("prueba"), Level.INFO, mensaje, error, null);
        return layout.doLayout(evento);
    }

    @ParameterizedTest(name = "patron #{0} del archivo")
    @ValueSource(ints = {0, 1})
    @DisplayName("B-41: cada linea termina en salto de linea real, sin un %n literal")
    void sinPorcentajeNLiteral(int cual) throws IOException {
        String linea = formatear(patronesDelArchivo().get(cual), "aporte cobrado 1234 -> APLICADO");

        assertThat(linea).doesNotContain("%n").endsWith(CoreConstants.LINE_SEPARATOR);
        assertThat(linea).contains("aporte cobrado 1234 -> APLICADO");
    }

    @Test
    @DisplayName("B-41: el enmascarado sigue aplicandose al mensaje en el patron de consola")
    void sigueEnmascarando() throws IOException {
        String linea = formatear(patronesDelArchivo().get(0), "token: abcdef123456");

        assertThat(linea).doesNotContain("abcdef123456").contains("[PROTEGIDO]");
    }

    /** Datos sinteticos: correo, token, cuenta y documento rotulado. */
    private static final String SENSIBLE =
            "fallo con correo ana.perez@example.com y token: tok-abc-999 y cuenta 10000123456789 y ci 9999999";

    @ParameterizedTest(name = "patron #{0} del archivo")
    @ValueSource(ints = {0, 1})
    @DisplayName("R12-07: la EXCEPCION tambien pasa por %maskPii (correo, token, cuenta y documento), y una sola vez")
    void laExcepcionSeEnmascara(int cual) throws IOException {
        String linea = formatear(
                patronesDelArchivo().get(cual), "operacion fallida " + SENSIBLE, new IllegalStateException(SENSIBLE));

        assertThat(linea)
                .doesNotContain("ana.perez@")
                .doesNotContain("tok-abc-999")
                .doesNotContain("10000123456789")
                .doesNotContain("9999999");
        // El stack sale UNA vez (no el %ex implicito de logback ademas del enmascarado).
        assertThat(linea.split("IllegalStateException", -1)).hasSize(2);
    }

    @Test
    @DisplayName(
            "R12-07: la linea del appender ESTRUCTURADO es JSON valido aunque el mensaje traiga comillas, tabs y saltos")
    void elJsonEsValido() throws IOException {
        String linea = formatear(
                patronesDelArchivo().get(1),
                "texto con \"comillas\", \ttab y\nsalto token=\"secreto\"",
                new IllegalStateException("con \"comillas\""));

        var nodo = new com.fasterxml.jackson.databind.ObjectMapper().readTree(linea);
        assertThat(nodo.get("mensaje").asText())
                .contains("\"comillas\"")
                .contains("\n")
                .doesNotContain("secreto");
        assertThat(nodo.get("excepcion").asText()).contains("IllegalStateException");
        assertThat(nodo.get("servicio").asText()).isEqualTo("prueba");
    }
}
