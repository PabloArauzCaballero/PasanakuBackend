package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * B-42 · el borde con Kafka de los avisos del ciclo lee lo que dicen los pactos, y rechaza lo que no se puede leer.
 *
 * <p>El rechazo es {@link IllegalArgumentException} a proposito: la plataforma (B-13) lo manda a la cola muerta sin
 * reintentar, porque reintentar un mensaje mal formado no lo arregla.
 */
class ConsumidorDeAvisosDelCicloKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();
    private static final UUID CORRELACION = UUID.randomUUID();

    private static JsonNode pacto(String archivo) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return JSON.readTree(Files.readString(raiz.resolve("contratos/pactos").resolve(archivo)));
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<String, String>("topico", 0, 0L, "clave", cuerpo);
        if (conCabeceras) {
            r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", CORRELACION.toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName(
            "pactoConAportes: el ejemplo de aportes-notificaciones-aporte-cobrado.json se lee con el pago, el usuario y el importe con moneda")
    void pactoConAportes() throws IOException {
        JsonNode ejemplo = pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");

        var cobro = ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(ejemplo.toString(), true));

        assertThat(cobro.eventoId()).isEqualTo(EVENTO);
        assertThat(cobro.pagoId())
                .isEqualTo(UUID.fromString(ejemplo.get("pagoId").asText()));
        assertThat(cobro.usuarioId())
                .isEqualTo(UUID.fromString(ejemplo.get("usuarioId").asText()));
        assertThat(cobro.monto())
                .isEqualByComparingTo(new BigDecimal(ejemplo.get("monto").asText()));
        assertThat(cobro.moneda()).isEqualTo("BOB");
        // B-58 (pacto v2): el rotulo del grupo y el periodo, tal cual.
        assertThat(cobro.rotulo().grupoNombre())
                .isEqualTo(ejemplo.get("grupoNombre").asText());
        assertThat(cobro.rotulo().periodoNumero())
                .isEqualTo(ejemplo.get("periodoNumero").asInt());
    }

    @Test
    @DisplayName("limite: un cobro v1 (sin grupoNombre ni periodoNumero) se sigue leyendo, sin rotulo")
    void cobroV1SinRotulo() throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        cuerpo.remove("grupoNombre");
        cuerpo.remove("periodoNumero");

        assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(cuerpo.toString(), true))
                        .rotulo())
                .isNull();
        // null explicito en los dos campos = no vino (el productor v2 no los pone si grupos no los informo).
        cuerpo.putNull("grupoNombre").putNull("periodoNumero");
        assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(cuerpo.toString(), true))
                        .rotulo())
                .isNull();
    }

    @Test
    @DisplayName("limite: el primer periodo (1) se lee y el nombre llega sin los espacios de los bordes")
    void primerPeriodo() throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        cuerpo.put("periodoNumero", 1).put("grupoNombre", "  Pasanaku de la feria  ");

        var rotulo = ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(cuerpo.toString(), true))
                .rotulo();

        assertThat(rotulo.periodoNumero()).isEqualTo(1);
        assertThat(rotulo.grupoNombre()).isEqualTo("Pasanaku de la feria");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "periodo-cero",
                "periodo-negativo",
                "periodo-decimal",
                "periodo-texto",
                "periodo-enorme",
                "nombre-en-blanco",
                "nombre-no-texto",
                "solo-nombre",
                "solo-periodo"
            })
    @DisplayName("invalido: un rotulo v2 que no cumple el pacto se rechaza con IllegalArgumentException (cola muerta)")
    void rechazaElRotuloMalFormado(String caso) throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        String texto =
                switch (caso) {
                    case "periodo-cero" -> cuerpo.put("periodoNumero", 0).toString();
                    case "periodo-negativo" -> cuerpo.put("periodoNumero", -1).toString();
                    case "periodo-decimal" -> cuerpo.put("periodoNumero", 1.5).toString();
                    case "periodo-texto" -> cuerpo.put("periodoNumero", "2").toString();
                    case "periodo-enorme" ->
                        cuerpo.put("periodoNumero", 3_000_000_000L).toString();
                    case "nombre-en-blanco" -> cuerpo.put("grupoNombre", "   ").toString();
                    case "nombre-no-texto" -> cuerpo.put("grupoNombre", 7).toString();
                    case "solo-nombre" -> cuerpo.without("periodoNumero").toString();
                    default -> cuerpo.without("grupoNombre").toString();
                };

        assertThatThrownBy(() -> ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(texto, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "nucleo-financiero-notificaciones-aporte-aplicado.json",
                "nucleo-financiero-notificaciones-aporte-no-aplicado.json"
            })
    @DisplayName("pactoConNucleo / pactoDelNoAplicado: el ejemplo del pacto se lee con el pago")
    void pactoConNucleo(String archivo) throws IOException {
        JsonNode ejemplo = pacto(archivo).get("ejemplo");

        var aplicado = ConsumidorDeAvisosDelCicloKafka.leerAplicado(registro(ejemplo.toString(), true));

        assertThat(aplicado.eventoId()).isEqualTo(EVENTO);
        assertThat(aplicado.pagoId())
                .isEqualTo(UUID.fromString(ejemplo.get("pagoId").asText()));
    }

    @Test
    @DisplayName("limite: el centavo se lee; el contexto del caso de uso lleva el correlation_id del evento")
    void elCentavoYLaCorrelacion() throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        cuerpo.put("monto", "0.01");

        var r = registro(cuerpo.toString(), true);

        assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(r).monto()).isEqualByComparingTo("0.01");
        assertThat(ConsumidorDeAvisosDelCicloKafka.contexto(r).traza().id()).isEqualTo(CORRELACION.toString());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "sin-usuario",
                "moneda-desconocida",
                "monto-cero",
                "monto-negativo",
                "tres-decimales",
                "pago-no-uuid",
                "no-es-objeto",
                "no-es-json"
            })
    @DisplayName(
            "invalido: un cobro mal formado se rechaza con IllegalArgumentException (va a la cola muerta sin reintento)")
    void rechazaElCobroMalFormado(String caso) throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        String texto =
                switch (caso) {
                    case "sin-usuario" -> cuerpo.without("usuarioId").toString();
                    case "moneda-desconocida" -> cuerpo.put("moneda", "EUR").toString();
                    case "monto-cero" -> cuerpo.put("monto", "0.00").toString();
                    case "monto-negativo" -> cuerpo.put("monto", "-25.00").toString();
                    case "tres-decimales" -> cuerpo.put("monto", "25.001").toString();
                    case "pago-no-uuid" -> cuerpo.put("pagoId", "no-es-un-uuid").toString();
                    case "no-es-objeto" -> "[]";
                    default -> "{no es json";
                };

        assertThatThrownBy(() -> ConsumidorDeAvisosDelCicloKafka.leerCobro(registro(texto, true)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("invalido: sin cabecera event_id el evento no se puede deduplicar y se rechaza")
    void rechazaSinCabeceras() throws IOException {
        String ejemplo = pacto("nucleo-financiero-notificaciones-aporte-aplicado.json")
                .get("ejemplo")
                .toString();

        assertThatThrownBy(() -> ConsumidorDeAvisosDelCicloKafka.leerAplicado(registro(ejemplo, false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("event_id");
    }

    @Test
    @DisplayName(
            "B-58: el consumidor de avisos esta ENCENDIDO por omision (el aviso exige el rotulo) y se apaga con la propiedad en false")
    void encendidoPorOmision() {
        var runner = new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withBean(
                        bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.class,
                        () -> org.mockito.Mockito.mock(bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.class))
                .withUserConfiguration(ConsumidorDeAvisosDelCicloKafka.class);

        runner.run(ctx -> assertThat(ctx).hasSingleBean(ConsumidorDeAvisosDelCicloKafka.class));
        runner.withPropertyValues("aportaya.notificaciones.avisos-del-ciclo.habilitado=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(ConsumidorDeAvisosDelCicloKafka.class));
    }

    @Test
    @DisplayName("R12-04: el tipo del cobro se lee (opcional: sin el, es el aporte al grupo)")
    void leeElTipo() throws IOException {
        ObjectNode cuerpo =
                (ObjectNode) pacto("aportes-notificaciones-aporte-cobrado.json").get("ejemplo");
        assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(
                                registro(cuerpo.put("tipo", "RECARGO_MORA").toString(), true))
                        .tipo())
                .isEqualTo("RECARGO_MORA");
        assertThat(ConsumidorDeAvisosDelCicloKafka.leerCobro(
                                registro(cuerpo.without("tipo").toString(), true))
                        .tipo())
                .isNull();
    }
}
