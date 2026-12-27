package bo.aportaya.auditoria.consumo;

import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorSinValor;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
import bo.aportaya.plataforma.dominio.Indicador;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link RegistroDeIndicadores}: escucha TODOS los temas {@code aportaya.<modulo>.indicador_calculado}
 * por patron, asi un servicio nuevo que publique sus indicadores no obliga a tocar esta clase. Un mensaje mal formado
 * se RECHAZA en vez de ignorarse.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.auditoria.consumo-de-indicadores.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeIndicadoresKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeIndicadoresKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RegistroDeIndicadores registro;

    public ConsumidorDeIndicadoresKafka(RegistroDeIndicadores registro) {
        this.registro = registro;
    }

    @KafkaListener(
            topicPattern = "aportaya\\.[a-z_]+\\.indicador_calculado",
            groupId = "${spring.application.name}-indicadores")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        IndicadorCalculado calculado = leer(mensaje);
        var resultado = registro.registrar(calculado);
        if (resultado == RegistroDeIndicadores.Resultado.SIN_DEFINICION) {
            BITACORA.warn(
                    "indicador {} del periodo {} sin definicion vigente: no se publica (AP-CU98-02)",
                    calculado.codigo(),
                    calculado.periodo());
        }
    }

    @KafkaListener(
            topicPattern = "aportaya\\.[a-z_]+\\.indicador_sin_valor",
            groupId = "${spring.application.name}-indicadores-sin-valor")
    public void alRecibirSinValor(ConsumerRecord<String, String> mensaje) {
        registro.registrarSinValor(leerSinValor(mensaje));
    }

    static IndicadorSinValor leerSinValor(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode cuerpo = JSON.readTree(mensaje.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new IndicadorSinValor(
                    UUID.fromString(cabecera(mensaje, "event_id")),
                    UUID.fromString(cabecera(mensaje, "correlation_id")),
                    new Hueco(
                            texto(cuerpo, "codigo"),
                            periodo(cuerpo),
                            cuerpo.hasNonNull("unidad") ? texto(cuerpo, "unidad") : null,
                            // Un motivo que no conocemos se rechaza aca, y no como un error de la base.
                            Indicador.Motivo.valueOf(texto(cuerpo, "motivo")).name(),
                            cuerpo.path("reconstruible").asBoolean(false),
                            calculadoEn(mensaje)));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String periodo(JsonNode cuerpo) {
        String periodo = texto(cuerpo, "periodo");
        if (!periodo.matches("^\\d{4}(-\\d{2}(-\\d{2})?)?$")) {
            throw new IllegalArgumentException("Periodo invalido: " + periodo);
        }
        return periodo;
    }

    static IndicadorCalculado leer(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode cuerpo = JSON.readTree(mensaje.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            String periodo = periodo(cuerpo);
            if (!cuerpo.hasNonNull("casos") || !cuerpo.get("casos").canConvertToLong()) {
                throw new IllegalArgumentException("El evento no trae casos");
            }
            return new IndicadorCalculado(
                    UUID.fromString(cabecera(mensaje, "event_id")),
                    UUID.fromString(cabecera(mensaje, "correlation_id")),
                    texto(cuerpo, "codigo"),
                    texto(cuerpo, "nombre"),
                    new BigDecimal(texto(cuerpo, "valor")),
                    texto(cuerpo, "unidad"),
                    periodo,
                    cuerpo.get("casos").asLong(),
                    cuerpo.path("provisorio").asBoolean(false),
                    cuerpo.path("reconstruible").asBoolean(false),
                    calculadoEn(mensaje),
                    detras(cuerpo),
                    siONo(cuerpo, "soloLibro"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    /** Un servicio que todavia no cuenta personas no manda el campo: se guarda igual, y si hay un minimo las areas no lo ven. */
    private static Detras detras(JsonNode cuerpo) {
        if (!cuerpo.hasNonNull("personas")) {
            return Detras.SIN_CONTAR;
        }
        if (!cuerpo.get("personas").canConvertToInt()) {
            throw new IllegalArgumentException("El evento cuenta personas de una forma que no se entiende");
        }
        return new Detras(
                cuerpo.get("personas").asLong(),
                siONo(cuerpo, "esSaldo"),
                cuerpo.hasNonNull("margen") ? new BigDecimal(texto(cuerpo, "margen")) : null);
    }

    /** Ausente es no. Mal escrito se rechaza: leerlo como «no» mostraria a las areas algo que es solo para el libro. */
    private static boolean siONo(JsonNode cuerpo, String campo) {
        if (cuerpo.hasNonNull(campo) && !cuerpo.get(campo).isBoolean()) {
            throw new IllegalArgumentException(campo + " no es verdadero ni falso");
        }
        return cuerpo.path(campo).asBoolean(false);
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    /** Cuando el dueño lo calculo, y no cuando llego: dos calculos del mismo periodo pueden llegar cruzados. */
    private static OffsetDateTime calculadoEn(ConsumerRecord<String, String> mensaje) {
        try {
            return Instant.parse(cabecera(mensaje, "occurred_at")).atOffset(ZoneOffset.UTC);
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("La cabecera occurred_at no es una fecha", ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
