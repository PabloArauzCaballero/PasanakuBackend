package bo.aportaya.transparencia.consumo;

import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.cabecera;
import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.texto;

import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.EntregaAcreditada;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * tanda2-l3l5 H1.S2.M14 · el borde con Kafka del sello por entrega: escucha {@code entregas.desembolso_acreditado}
 * (pacto {@code contratos/pactos/entregas-transparencia-entrega-acreditada.json}). Lee solo identificadores e instante
 * ({@code entregaId}, {@code grupoId}, {@code acreditadoEn}): ni el importe ni el asiento que viajan en el mismo evento.
 *
 * <p>Un mensaje al que le falta algo se RECHAZA (excepcion): ignorarlo dejaria una entrega acreditada sin sello. Un
 * evento anterior a la ampliacion del pacto (sin {@code grupoId}) tambien se rechaza y no se marca consumido: quien
 * despliegue primero {@code entregas} no deja eventos viejos en la cola (expandir antes de consumir, regla 98.1.3).
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.sello-por-periodo.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeEntregaAcreditadaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeEntregaAcreditadaKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU72SellarAlRecaudarseElPeriodo sellar;

    public ConsumidorDeEntregaAcreditadaKafka(CU72SellarAlRecaudarseElPeriodo sellar) {
        this.sellar = sellar;
    }

    @KafkaListener(
            topics = "aportaya.entregas.desembolso_acreditado",
            groupId = "${spring.application.name}-sello-por-entrega")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        EntregaAcreditada aviso = leer(registro);
        var salida = sellar.procesarEntrega(aviso);
        BITACORA.info(
                "entrega acreditada {} (grupo {}, entrega {}) -> {}",
                aviso.eventoId(),
                aviso.grupoId(),
                aviso.entregaId(),
                salida.resultado());
    }

    public static EntregaAcreditada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new EntregaAcreditada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "entregaId")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    OffsetDateTime.parse(texto(cuerpo, "acreditadoEn")));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeParseException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
