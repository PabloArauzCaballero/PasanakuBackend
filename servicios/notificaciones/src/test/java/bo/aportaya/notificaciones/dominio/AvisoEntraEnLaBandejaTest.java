package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Un aviso que no entra en la bandeja NO se guarda: la base lo rechaza, el evento va a la cola de fallos y la persona no se
 * entera. Aca se arma cada texto vigente de la app con los valores mas largos que admite cada dato.
 */
class AvisoEntraEnLaBandejaTest {

    /** {@code bandeja_entrada.resumen VARCHAR(300)} y {@code titulo VARCHAR(120)}. */
    private static final int RESUMEN = 300;

    private static final int TITULO = 120;
    private static final String IMPORTE = "999999999999.99 BOB"; // DECIMAL(14,2)
    private static final String DIA_Y_HORA = "31/12/2026 23:59";
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");

    /** El valor mas largo de cada variable. Una nueva tiene que declararse aca, con su columna. */
    private static final Map<String, String> MAS_LARGO = new HashMap<>();

    static {
        for (String importe : new String[] {"monto", "saldo", "deuda", "monto_mora", "monto_cuota"}) {
            MAS_LARGO.put(importe, IMPORTE);
        }
        for (String fecha : new String[] {"fecha", "fecha_hora", "fecha_limite", "desde"}) {
            MAS_LARGO.put(fecha, DIA_Y_HORA);
        }
        for (String dia :
                new String[] {"fecha_primera", "fecha_inicio", "fecha_sorteo", "fecha_turno", "vigente_desde"}) {
            MAS_LARGO.put(dia, "31/12/2026");
        }
        for (String numero : new String[] {"periodo", "total", "cupos", "cuotas", "dias", "dias_habiles", "minutos"}) {
            MAS_LARGO.put(numero, "999");
        }
        MAS_LARGO.put("turno", "11, 12 y 13");
        MAS_LARGO.put("grupo", "g".repeat(120)); // grupo.nombre VARCHAR(120)
        MAS_LARGO.put("que", "terminar el grupo antes de tiempo"); // LecturaDelGrupo.votacionFrenada
        MAS_LARGO.put("codigo", "c".repeat(20)); // registro_incumplimiento.codigo_expediente VARCHAR(20)
        MAS_LARGO.put("comprobante", "u".repeat(36));
        MAS_LARGO.put("vigencia", "hasta el " + DIA_Y_HORA); // LecturaDeResoluciones.restringida, el mas largo
        // LecturaDeExpedientes.asunto, el mas largo de sus casos.
        MAS_LARGO.put("asunto", "un hecho en tu pasanaku que tenemos que revisar, por " + IMPORTE);
        MAS_LARGO.put("respuesta", "r".repeat(150)); // LecturaDeCompras: una frase fija por resultado
        MAS_LARGO.put("cuenta", "****" + "9".repeat(8));
        MAS_LARGO.put("que_corregir", "q".repeat(80)); // LecturaDeRechazos.queCorregir, una frase fija por motivo
        // LecturaDeAfectados: todos los tipos juntos y las frases mas largas.
        MAS_LARGO.put(
                "datos",
                "nombre, contacto, documento, fotos de verificación, cuenta bancaria, movimientos y contraseña");
        MAS_LARGO.put("desde", "no sabemos desde cuándo");
        MAS_LARGO.put("que_hacer", "Desconfiá de quien te llame o escriba pidiendo códigos o claves.");
        for (String texto : new String[] {
            "ciudad",
            "concepto",
            "detalle",
            "dispositivo",
            "entidad",
            "estado",
            "insignia",
            "invitante",
            "numero",
            "operacion",
            "resultado",
            "sancion",
            "telefono_enmascarado",
            "version",
            "causal",
            "motivo"
        }) {
            MAS_LARGO.put(texto, "t".repeat(40));
        }
    }

    @Test
    @DisplayName("todo texto vigente de la app entra en la bandeja con los datos mas largos posibles")
    void todosEntran() throws Exception {
        JsonNode semilla = new ObjectMapper()
                .readTree(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../infra/seeders/minimos/15-eventos-y-plantillas.json")
                        .normalize()
                        .toFile());
        Map<String, JsonNode> vigentes = new TreeMap<>();
        for (JsonNode bloque : semilla.path("bloques")) {
            if (!"version_plantilla".equals(bloque.path("tabla").asText())) {
                continue;
            }
            for (JsonNode v : bloque.path("filas")) {
                String codigo = v.path("plantilla_id").path("codigo").asText();
                if (codigo.endsWith("_IN_APP")) {
                    vigentes.merge(
                            codigo,
                            v,
                            (a, b) -> a.path("version").asInt()
                                            > b.path("version").asInt()
                                    ? a
                                    : b);
                }
            }
        }
        assertThat(vigentes).hasSizeGreaterThan(50);

        Map<String, Integer> noEntran = new TreeMap<>();
        vigentes.forEach((codigo, v) -> {
            int cuerpo = armar(codigo, v.path("cuerpo").asText()).length();
            int titulo = armar(codigo, v.path("asunto").asText()).length();
            if (cuerpo > RESUMEN || titulo > TITULO) {
                noEntran.put(codigo, Math.max(cuerpo, titulo));
            }
        });
        assertThat(noEntran).isEmpty();
    }

    private static String armar(String codigo, String texto) {
        return VARIABLE.matcher(texto).replaceAll(m -> {
            String valor = MAS_LARGO.get(m.group(1));
            assertThat(valor)
                    .as("%s usa {{%s}}: declara su valor mas largo", codigo, m.group(1))
                    .isNotNull();
            return Matcher.quoteReplacement(valor);
        });
    }
}
