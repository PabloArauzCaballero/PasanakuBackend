package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.CierreConReintento;
import bo.aportaya.garantia.aplicacion.CrearFondoDelGrupo;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Modelo A · el fondo sigue al grupo: nace con {@code grupos.grupo_iniciado} y se cierra con {@code grupos.ciclo_cerrado}.
 * Con el interruptor apagado no existe y nadie lee esos temas desde garantia. Las dos operaciones se pueden repetir.
 */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ConsumidorDeCicloDelGrupoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCicloDelGrupoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CrearFondoDelGrupo crear;
    private final CierreConReintento cierre;

    private final Reloj reloj;

    public ConsumidorDeCicloDelGrupoKafka(CrearFondoDelGrupo crear, CierreConReintento cierre, Reloj reloj) {
        this.reloj = reloj;
        this.crear = crear;
        this.cierre = cierre;
    }

    @KafkaListener(topics = "aportaya.grupos.grupo_iniciado", groupId = "${spring.application.name}-fondo-del-grupo")
    public void alIniciar(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        UUID grupo = UUID.fromString(cuerpo.path("grupoId").asText());
        // Historia releida al encender: un grupo cuyo primer periodo ya vencio no nacio con fondo.
        String finDelPrimero = cuerpo.path("periodo").path("fechaFinGracia").asText("");
        if (!finDelPrimero.isEmpty() && LocalDate.parse(finDelPrimero).isBefore(reloj.hoy())) {
            return;
        }
        boolean creado =
                crear.alIniciar(grupo, Moneda.valueOf(cuerpo.path("moneda").asText()), correlacion(registro));
        BITACORA.info("fondo del grupo {} -> {}", grupo, creado ? "creado" : "ya estaba");
    }

    @KafkaListener(topics = "aportaya.grupos.ciclo_cerrado", groupId = "${spring.application.name}-cierre-del-fondo")
    public void alTerminar(ConsumerRecord<String, String> registro) {
        UUID grupo = UUID.fromString(cuerpo(registro).path("grupoId").asText());
        boolean cerrado = cierre.intentar(grupo, correlacion(registro));
        BITACORA.info("cierre del fondo del grupo {} -> {}", grupo, cerrado ? "hecho" : "frenado, se reintenta");
    }

    /** Un mensaje que no se puede leer se rechaza: no se crea ni se cierra nada sobre un dato supuesto. */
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

    private static UUID correlacion(ConsumerRecord<String, String> registro) {
        var cabecera = registro.headers().lastHeader("correlation_id");
        if (cabecera == null || cabecera.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera correlation_id");
        }
        return UUID.fromString(new String(cabecera.value(), StandardCharsets.UTF_8));
    }
}
