package bo.aportaya.auditoria.consumo;

import bo.aportaya.auditoria.aplicacion.AbrirIncidentePorHecho;
import bo.aportaya.auditoria.dominio.HechoGrave;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AbrirIncidentePorHecho}. Del mensaje solo usa el sobre y la clave (el registro afectado): la
 * carga puede traer importes y no se copia a ningun lado (regla 90.2). Sin interruptor: apagado, nadie se entera.
 */
@Component
public class ConsumidorDeHechosGravesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeHechosGravesKafka.class);

    private final AbrirIncidentePorHecho incidentes;

    public ConsumidorDeHechosGravesKafka(AbrirIncidentePorHecho incidentes) {
        this.incidentes = incidentes;
    }

    @KafkaListener(
            topics = {
                "aportaya.transparencia.cadena_rota",
                "aportaya.transparencia.sorteo_verificacion_fallida",
                "aportaya.nucleo_financiero.extracto_descuadrado",
                "aportaya.nucleo_financiero.discrepancia_detectada",
                "aportaya.tarifas.liquidacion_descuadrada"
            },
            groupId = "${spring.application.name}-hechos-graves")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        var hecho = leer(mensaje);
        var resultado = incidentes.abrir(hecho.eventoId(), hecho.tipo(), hecho.agregadoId(), hecho.correlacion());
        BITACORA.warn("CU-159 · {} sobre {}: {}", hecho.tipo().evento(), hecho.agregadoId(), resultado);
    }

    record Hecho(UUID eventoId, UUID correlacion, HechoGrave tipo, UUID agregadoId) {}

    static Hecho leer(ConsumerRecord<String, String> mensaje) {
        String tipo = cabecera(mensaje, "type");
        if (mensaje.key() == null) {
            throw new IllegalArgumentException("El evento no trae la clave");
        }
        return new Hecho(
                UUID.fromString(cabecera(mensaje, "event_id")),
                UUID.fromString(cabecera(mensaje, "correlation_id")),
                HechoGrave.de(tipo).orElseThrow(() -> new IllegalArgumentException("Tipo de evento ajeno: " + tipo)),
                UUID.fromString(mensaje.key()));
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        var h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
