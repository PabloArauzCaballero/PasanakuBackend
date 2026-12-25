package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.infraestructura.tiempo_real.ConsumidorDeEventosPublicadosKafka;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regla 98.8.2 · el consumidor del fan-out (L2) contra lo que el productor REAL de L1 escribio en el outbox
 * ({@code CU152EnviarMensaje} → {@code EventosDelChat}, PostgreSQL real), no contra el doble de L1. Correcto (la carga
 * real cumple el esquema y el consumidor la entiende), limite ({@code version} viaja como cadena, {@code mensajeId}
 * vacio) e invalido (carga ilegible o sin conversacion).
 */
class ContratoConL1RealResilienciaTest extends BaseDelChat {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TEMA = "aportaya.conversaciones.evento_publicado";

    private ObjectNode cargaReal(String tipo, UUID conversacion) {
        String texto = dsl.fetchValue(
                        "SELECT payload::text FROM conversaciones.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        conversacion,
                        tipo)
                .toString();
        try {
            return (ObjectNode) JSON.readTree(texto);
        } catch (Exception ilegible) {
            throw new IllegalStateException(ilegible);
        }
    }

    private static JsonNode esquema(String nombre) throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/esquemas-eventos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(Files.readString(raiz.resolve("contratos/esquemas-eventos/" + nombre + ".json")));
    }

    private static void cumpleElEsquema(JsonNode carga, JsonNode esquema) {
        Set<String> declaradas = new HashSet<>();
        esquema.get("properties").fieldNames().forEachRemaining(declaradas::add);
        Set<String> traidas = new HashSet<>();
        carga.fieldNames().forEachRemaining(traidas::add);
        assertThat(traidas).as("additionalProperties=false: ni de mas").isSubsetOf(declaradas);
        esquema.get("required").forEach(r -> assertThat(carga.has(r.asText()))
                .as("requerido " + r.asText())
                .isTrue());
        esquema.get("properties").properties().forEach(p -> {
            if ("string".equals(p.getValue().path("type").asText())) {
                assertThat(carga.get(p.getKey()).isTextual())
                        .as("tipo string de " + p.getKey())
                        .isTrue();
            }
        });
    }

    private static ConsumerRecord<String, String> registro(String valor) {
        return new ConsumerRecord<>(TEMA, 0, 0L, "k", valor);
    }

    @Test
    @DisplayName("correcto y limite: el evento_publicado REAL de L1 cumple el esquema y el fan-out lo difunde")
    void eventoPublicadoReal() throws Exception {
        UUID cliente = usuario();
        UUID socio = usuario();
        UUID conversacion = conversacion(cliente, socio);
        cu152.enviarComo(conversacion, texto("hola"), como(cliente));

        ObjectNode carga = cargaReal("conversaciones.evento_publicado", conversacion);
        cumpleElEsquema(carga, esquema("conversaciones.evento_publicado"));
        assertThat(carga.get("version").isTextual())
                .as("la version viaja como cadena en el contrato")
                .isTrue();

        List<String> difundido = new ArrayList<>();
        new ConsumerDelFanOut(difundido).alRecibir(registro(carga.toString()));

        assertThat(difundido)
                .containsExactly(conversacion + "|" + carga.get("version").asText());
    }

    @Test
    @DisplayName("correcto: el mensaje_recibido REAL de L1 cumple el esquema (destinatarios = lista de UUID en texto)")
    void mensajeRecibidoReal() throws Exception {
        UUID cliente = usuario();
        UUID socio = usuario();
        UUID conversacion = conversacion(cliente, socio);
        cu152.enviarComo(conversacion, texto("hola"), como(cliente));

        ObjectNode carga = cargaReal("conversaciones.mensaje_recibido", conversacion);
        cumpleElEsquema(carga, esquema("conversaciones.mensaje_recibido"));
        assertThat(carga.get("destinatarios").isArray()).isTrue();
        carga.get("destinatarios")
                .forEach(d -> assertThat(UUID.fromString(d.asText())).isNotNull());
        assertThat(carga.get("mensajeId").asText()).isNotBlank();
        assertThat(carga.toString())
                .as("la carga no lleva el texto del mensaje (regla 90.2.1)")
                .doesNotContain("hola");
    }

    @Test
    @DisplayName("invalido: una carga ilegible o sin conversacion se rechaza, no se difunde")
    void cargaInvalida() {
        List<String> difundido = new ArrayList<>();
        var consumidor = new ConsumerDelFanOut(difundido);

        assertThatThrownBy(() -> consumidor.alRecibir(registro("{no es json")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumidor.alRecibir(registro("{\"version\":\"3\"}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumidor.alRecibir(new ConsumerRecord<String, String>(TEMA, 0, 0L, "k", null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(difundido).isEmpty();
    }

    /** El consumidor real con una difusion que solo registra lo que le llega. */
    private static final class ConsumerDelFanOut extends ConsumidorDeEventosPublicadosKafka {
        ConsumerDelFanOut(List<String> destino) {
            super((conversacion, version, cliente, socio) -> destino.add(conversacion + "|" + version));
        }
    }
}
