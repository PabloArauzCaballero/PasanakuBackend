package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.CrearLaCuotaDelFondo;
import bo.aportaya.aportes.aplicacion.CrearLaCuotaDelFondo.Calculado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link CrearLaCuotaDelFondo}. */
@Component
public class ConsumidorDeAportesAlFondoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CrearLaCuotaDelFondo cuota;

    public ConsumidorDeAportesAlFondoKafka(CrearLaCuotaDelFondo cuota) {
        this.cuota = cuota;
    }

    @KafkaListener(
            topics = "aportaya.garantia.aporte_al_fondo_calculado",
            groupId = "${spring.application.name}-cuota-del-fondo")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        cuota.crear(leer(registro));
    }

    static Calculado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new Calculado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(c.path("grupoId").asText()),
                    UUID.fromString(c.path("periodoId").asText()),
                    UUID.fromString(c.path("cupoId").asText()),
                    UUID.fromString(c.path("participanteId").asText()),
                    Dinero.de(
                            c.path("monto").asText(),
                            Moneda.valueOf(c.path("moneda").asText())),
                    LocalDate.parse(c.path("fechaLimitePago").asText()),
                    LocalDate.parse(c.path("fechaFinGracia").asText()));
        } catch (JsonProcessingException
                | IllegalArgumentException
                | DateTimeParseException
                | ErrorDeDominio
                | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
