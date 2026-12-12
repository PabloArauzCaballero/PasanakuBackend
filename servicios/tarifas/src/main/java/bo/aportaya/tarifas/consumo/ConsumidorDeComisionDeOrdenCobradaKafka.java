package bo.aportaya.tarifas.consumo;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.OrdenCobrada;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link DevengarComisionDeOrdenCobrada}: escucha {@code aportes.comision_de_orden_cobrada}
 * (H3.S8.M3, pacto {@code contratos/pactos/aportes-tarifas-comision-cobrada.json}).
 *
 * <p>No decide nada: lee las cabeceras {@code event_id} y {@code correlation_id} y el cuerpo; el resto lo decide el caso de
 * uso. Un mensaje al que le falta algo, con un identificador que no es UUID, un importe mal formado, negativo o cero, o una
 * moneda desconocida, se RECHAZA (excepcion): perderlo en silencio deja una comision cobrada sin devengar ni asentar.
 *
 * <p>Encendido por omision ({@code aportaya.comisiones.devengo-consumo-habilitado}); apagarlo es una decision de
 * operaciones. Un rechazo NO marca el evento como consumido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.comisiones.devengo-consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeComisionDeOrdenCobradaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeComisionDeOrdenCobradaKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DevengarComisionDeOrdenCobrada devengar;

    public ConsumidorDeComisionDeOrdenCobradaKafka(DevengarComisionDeOrdenCobrada devengar) {
        this.devengar = devengar;
    }

    @KafkaListener(
            topics = "aportaya.aportes.comision_de_orden_cobrada",
            groupId = "${spring.application.name}-comision-de-orden-cobrada")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        OrdenCobrada orden = leer(registro);
        var resultado = devengar.procesar(orden);
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info("comision de orden cobrada {} (orden {}) -> {}", orden.eventoId(), orden.ordenId(), resultado);
    }

    static OrdenCobrada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El evento no es un objeto");
            }
            Dinero monto = Dinero.de(new BigDecimal(texto(c, "monto")), Moneda.valueOf(texto(c, "moneda")));
            if (monto.esNegativo() || monto.esCero()) {
                throw new IllegalArgumentException("La comision del evento no es positiva");
            }
            return new OrdenCobrada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(c, "ordenId")),
                    UUID.fromString(texto(c, "pagoId")),
                    UUID.fromString(texto(c, "grupoId")),
                    UUID.fromString(texto(c, "usuarioId")),
                    UUID.fromString(texto(c, "cotizacionId")),
                    monto,
                    OffsetDateTime.parse(texto(c, "cobradoEn")));
        } catch (JsonProcessingException | RuntimeException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || !cuerpo.get(campo).isTextual()) {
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
