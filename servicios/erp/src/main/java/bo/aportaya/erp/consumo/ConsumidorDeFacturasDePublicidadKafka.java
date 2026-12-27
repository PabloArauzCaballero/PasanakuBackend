package bo.aportaya.erp.consumo;

import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad;
import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad.FacturaGenerada;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CuentaPorFacturaDePublicidad}. Un mensaje sin moneda, con un importe que no es un monto o
 * mal formado se RECHAZA ({@link IllegalArgumentException}, cola muerta): un importe no se adivina.
 */
@Component
@ConditionalOnProperty(name = CuentaPorFacturaDePublicidad.INTERRUPTOR, havingValue = "true")
public class ConsumidorDeFacturasDePublicidadKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeFacturasDePublicidadKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    /** El proceso del sistema que abre estas cuentas. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1b");

    private final CuentaPorFacturaDePublicidad cuentas;

    public ConsumidorDeFacturasDePublicidadKafka(CuentaPorFacturaDePublicidad cuentas) {
        this.cuentas = cuentas;
    }

    @KafkaListener(
            topics = "aportaya.publicidad.factura_publicidad_generada",
            groupId = "${spring.application.name}-facturas-publicidad")
    public void alGenerar(ConsumerRecord<String, String> registro) {
        FacturaGenerada factura = leer(registro);
        var traza =
                new Traza(UUID.fromString(cabecera(registro, "correlation_id")).toString());
        var resultado = cuentas.abrir(factura, ContextoSesion.deSistema(PROCESO, traza));
        BITACORA.info("factura de publicidad {} -> {}", factura.facturaId(), resultado);
    }

    static FacturaGenerada leer(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        return new FacturaGenerada(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(texto(cuerpo, "facturaPublicidadId")),
                importe(cuerpo, "montoTotal"),
                Moneda.valueOf(texto(cuerpo, "moneda")));
    }

    static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null) {
                throw new IllegalArgumentException("El evento llego vacio");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    static BigDecimal importe(JsonNode cuerpo, String campo) {
        BigDecimal monto = new BigDecimal(texto(cuerpo, campo));
        if (monto.signum() <= 0 || monto.scale() > 2) {
            throw new IllegalArgumentException("El importe del evento no es un monto valido");
        }
        return monto;
    }

    static String texto(JsonNode cuerpo, String campo) {
        JsonNode v = cuerpo.path(campo);
        if (!v.isTextual() || v.asText().isBlank()) {
            throw new IllegalArgumentException("Falta el campo " + campo);
        }
        return v.asText();
    }

    static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
