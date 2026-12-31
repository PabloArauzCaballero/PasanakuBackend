package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link ReintegrarAlFondo}: reposiciones pagadas, sobrantes y reversas de una reposicion. */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ConsumidorDeReintegrosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReintegrosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ReintegrarAlFondo reintegros;

    public ConsumidorDeReintegrosKafka(ReintegrarAlFondo reintegros) {
        this.reintegros = reintegros;
    }

    @KafkaListener(topics = "aportaya.aportes.reposicion_pagada", groupId = "${spring.application.name}-reposiciones")
    public void alPagarse(ConsumerRecord<String, String> registro) {
        anotar(reintegros.reposicion(leer(registro, "transaccionId")));
    }

    @KafkaListener(
            topics = "aportaya.aportes.cobertura_sobrante",
            groupId = "${spring.application.name}-coberturas-sobrantes")
    public void alSobrar(ConsumerRecord<String, String> registro) {
        anotar(reintegros.sobrante(leer(registro, "coberturaId")));
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.transaccion_reversada",
            groupId = "${spring.application.name}-reposiciones-reversadas")
    public void alReversar(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        reintegros.reversar(
                uuid(cabecera(registro, "event_id")),
                uuid(cabecera(registro, "correlation_id")),
                uuid(cuerpo.path("transaccionOriginalId").asText()));
    }

    static Vuelta leer(ConsumerRecord<String, String> registro, String referencia) {
        JsonNode cuerpo = cuerpo(registro);
        try {
            return new Vuelta(
                    uuid(cabecera(registro, "event_id")),
                    uuid(cabecera(registro, "correlation_id")),
                    uuid(cuerpo.path("grupoId").asText()),
                    uuid(cuerpo.path("obligacionId").asText()),
                    uuid(cuerpo.path(referencia).asText()),
                    // Falta en los hechos anteriores al campo: la partida queda sin saber a quien devolver.
                    cuerpo.hasNonNull("participanteId")
                            ? uuid(cuerpo.path("participanteId").asText())
                            : null,
                    Dinero.de(
                            cuerpo.path("monto").asText(),
                            Moneda.valueOf(cuerpo.path("moneda").asText())));
        } catch (IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static void anotar(ReintegrarAlFondo.Resultado resultado) {
        // Sin deuda que abonar y con plata ya movida, lo resuelve Tesoreria. Sin importes ni datos (regla 90.2).
        if (resultado == ReintegrarAlFondo.Resultado.SIN_DEUDA) {
            BITACORA.warn("reintegro al fondo sin deuda que abonar: requiere revision de Tesoreria");
        }
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static UUID uuid(String texto) {
        return UUID.fromString(texto);
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
