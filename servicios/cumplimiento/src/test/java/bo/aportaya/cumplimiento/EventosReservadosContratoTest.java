package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que este servicio publica no puede delatar a nadie: ni que una operacion alcanzo un umbral, ni la condicion PEP, ni el
 * riesgo de una persona, ni un caso con su nombre. Cualquiera con acceso a la mensajeria leeria esos eventos.
 */
class EventosReservadosContratoTest {

    private static final Pattern EMITIDO =
            Pattern.compile("(?:new EventoDominio\\(\\s*|TIPO = )\"(cumplimiento\\.[a-z_]+)\"", Pattern.DOTALL);
    private static final Pattern TEMA_RESERVADO =
            Pattern.compile("umbral|uif|operacion|pep|sospech|limites|perfil|kyc|alerta|decidido|triad");
    /** Los unicos que dicen de quien son, con los unicos campos que pueden llevar. Sumar uno es una decision, no un olvido. */
    private static final Map<String, Set<String>> CON_PERSONA = Map.of(
            "cumplimiento.consentimiento_registrado", Set.of("usuarioId", "finalidad"),
            "cumplimiento.contrato_aceptado", Set.of("usuarioId", "contratoId", "version"),
            "cumplimiento.diligencia_elevada", Set.of("usuarioId", "nivel", "elevadaEn"),
            "cumplimiento.diligencia_observada", Set.of("usuarioId", "faltantes"),
            "cumplimiento.salidas_actualizadas", Set.of("usuarioId", "habilitadas", "decididaEn"));

    /** El extractor no puede armar su esquema; su carga son datos de la prueba de continuidad, sin personas. */
    private static final Set<String> SIN_ESQUEMA = Set.of("cumplimiento.prueba_continuidad_registrada");

    private static Path raiz;
    private static final Set<String> EMITIDOS = new TreeSet<>();

    @BeforeAll
    static void leer() throws IOException {
        raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/esquemas-eventos"))) {
            raiz = raiz.getParent();
        }
        try (var fuentes = Files.walk(raiz.resolve("servicios/cumplimiento/src/main/java"))) {
            for (Path f : fuentes.filter(p -> p.toString().endsWith(".java")).toList()) {
                var m = EMITIDO.matcher(Files.readString(f));
                while (m.find()) {
                    EMITIDOS.add(m.group(1));
                }
            }
        }
    }

    @Test
    @DisplayName("ningun evento avisa de umbrales, PEP, riesgo, alertas ni decisiones")
    void sinTemasReservados() {
        assertThat(EMITIDOS).hasSizeGreaterThan(15);
        assertThat(EMITIDOS).allMatch(tipo -> !TEMA_RESERVADO.matcher(tipo).find(), "no nombra un tema reservado");
    }

    @Test
    @DisplayName("solo cinco eventos dicen de que persona son, y ninguno por que")
    void personasSoloDondeCorresponde() throws IOException {
        Map<String, Set<String>> conPersona = new TreeMap<>();
        for (String tipo : EMITIDOS) {
            if (SIN_ESQUEMA.contains(tipo)) {
                continue;
            }
            Path esquema = raiz.resolve("contratos/esquemas-eventos/" + tipo + ".json");
            assertThat(esquema).as("todo evento tiene su esquema publicado").exists();
            Set<String> campos = new TreeSet<>();
            new ObjectMapper()
                    .readTree(Files.readString(esquema))
                    .path("properties")
                    .fieldNames()
                    .forEachRemaining(campos::add);
            if (campos.stream().anyMatch(c -> List.of("usuarioId", "titularId", "personaId", "participanteId")
                    .contains(c))) {
                conPersona.put(tipo, campos);
            }
        }
        assertThat(conPersona).isEqualTo(CON_PERSONA);
    }
}
