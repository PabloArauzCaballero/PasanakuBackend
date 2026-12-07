package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.EventoRecibido;
import com.fasterxml.jackson.core.JsonProcessingException;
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

/**
 * El borde con Kafka de {@link AsentarEnElMayorLoDelSocio}: lee el sobre (cabeceras {@code event_id}, {@code type},
 * {@code correlation_id}; cuerpo JSON) y se lo entrega. Un mensaje ilegible se RECHAZA, no se ignora: perder en silencio un
 * asiento es el peor fallo de un libro.
 *
 * <p><b>Apagado por omision</b> ({@code aportaya.contabilidad.consumo-de-socios.habilitado}); encendido en los perfiles
 * {@code local} y {@code test}. La billetera del socio hereda la cuenta 2.3.02 del plan MINIMO (decision de Pablo,
 * 2026-12-06); en produccion se enciende con {@code CONSUMO_DE_SOCIOS_HABILITADO=true} cuando el mapeo de
 * {@code SALDO_USUARIOS} sea real. Un rechazo NO marca el evento como consumido: reprocesar el tema repite solo lo que
 * falto.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-socios.habilitado", havingValue = "true")
public class ConsumidorDeMayorDeSociosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeMayorDeSociosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AsentarEnElMayorLoDelSocio consumo;

    public ConsumidorDeMayorDeSociosKafka(AsentarEnElMayorLoDelSocio consumo) {
        this.consumo = consumo;
    }

    @KafkaListener(
            topics = {
                "aportaya.nucleo_financiero.pago_a_aliado_asentado",
                "aportaya.nucleo_financiero.retiro_pagado",
                "aportaya.nucleo_financiero.transaccion_reversada"
            },
            groupId = "${spring.application.name}-mayor-de-socios")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        var salida = consumo.procesar(evento);
        // Identificadores y resultado, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info("evento {} ({}) -> {}", evento.eventoId(), evento.tipo(), salida.resultado());
    }

    static EventoRecibido leer(ConsumerRecord<String, String> registro) {
        try {
            return new EventoRecibido(
                    UUID.fromString(cabecera(registro, "event_id")),
                    cabecera(registro, "type"),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    JSON.readTree(registro.value()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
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
