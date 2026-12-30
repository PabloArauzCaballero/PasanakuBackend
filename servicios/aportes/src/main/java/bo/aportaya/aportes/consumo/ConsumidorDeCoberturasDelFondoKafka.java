package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.AplicarLaCoberturaDelFondo;
import bo.aportaya.aportes.aplicacion.AplicarLaCoberturaDelFondo.Cobertura;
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
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AplicarLaCoberturaDelFondo}: escucha {@code garantia.cobertura_aplicada}. Ese aviso solo
 * sale con el modelo A encendido en garantia; apagado, por aqui no pasa nada.
 */
@Component
public class ConsumidorDeCoberturasDelFondoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCoberturasDelFondoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AplicarLaCoberturaDelFondo cobertura;

    public ConsumidorDeCoberturasDelFondoKafka(AplicarLaCoberturaDelFondo cobertura) {
        this.cobertura = cobertura;
    }

    @KafkaListener(
            topics = "aportaya.garantia.cobertura_aplicada",
            groupId = "${spring.application.name}-cobertura-del-fondo")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        Cobertura aviso = leer(registro);
        var resultado = cobertura.aplicar(aviso);
        // Identificadores y resultado, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info("cobertura {} de la cuota {} -> {}", aviso.coberturaId(), aviso.obligacionId(), resultado);
    }

    static Cobertura leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            JsonNode asiento = cuerpo == null ? null : cuerpo.get("asiento");
            if (asiento == null) {
                throw new IllegalArgumentException("El evento no trae el asiento");
            }
            return new Cobertura(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(asiento, "origenId")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    UUID.fromString(texto(cuerpo, "obligacionId")),
                    UUID.fromString(texto(cuerpo, "deudaId")),
                    Dinero.de(texto(cuerpo, "monto"), Moneda.valueOf(texto(cuerpo, "moneda"))));
        } catch (JsonProcessingException | IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        if (!nodo.hasNonNull(campo) || nodo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return nodo.get(campo).asText();
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
