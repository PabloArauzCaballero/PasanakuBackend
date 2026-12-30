package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.AvisarReposicionPagada;
import bo.aportaya.aportes.aplicacion.AvisarReposicionPagada.Aplicada;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisarReposicionPagada}: de {@code aporte_aplicado} mira lo que entro al fondo. */
@Component
public class ConsumidorDeReposicionesKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisarReposicionPagada reposiciones;

    public ConsumidorDeReposicionesKafka(AvisarReposicionPagada reposiciones) {
        this.reposiciones = reposiciones;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_aplicado",
            groupId = "${spring.application.name}-reposiciones")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        leer(registro, "FONDO_REPOSICION").ifPresent(reposiciones::avisar);
        leer(registro, "FONDO_APORTE").ifPresent(reposiciones::avisarAporte);
    }

    /** Vacio si el aporte no fue a ese destino. */
    static Optional<Aplicada> leer(ConsumerRecord<String, String> registro, String destino) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            if (!destino.equals(cuerpo.path("destino").asText())) {
                return Optional.empty();
            }
            return Optional.of(new Aplicada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "obligacionId")),
                    UUID.fromString(texto(cuerpo, "pagoId")),
                    UUID.fromString(texto(cuerpo, "transaccionId")),
                    Dinero.de(texto(cuerpo, "monto"), Moneda.valueOf(texto(cuerpo, "moneda")))));
        } catch (JsonProcessingException | IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
