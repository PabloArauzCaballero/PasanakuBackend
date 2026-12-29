package bo.aportaya.entregas.consumo;

import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta;
import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta.PeriodoAbierto;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisarCobroSinCuenta}: escucha {@code grupos.periodo_abierto} (el mismo hecho del pacto
 * {@code grupos-aportes-periodo-abierto.json}; lo que se usa de el, en {@code grupos-entregas-periodo-abierto.json}).
 *
 * <p>Se enciende con la entrega automatica porque necesita la copia de los turnos ({@link ConsumidorDeTurnosAsignadosKafka}).
 */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class ConsumidorDePeriodoAbiertoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDePeriodoAbiertoKafka.class);

    private final AvisarCobroSinCuenta avisar;

    public ConsumidorDePeriodoAbiertoKafka(AvisarCobroSinCuenta avisar) {
        this.avisar = avisar;
    }

    @KafkaListener(topics = "aportaya.grupos.periodo_abierto", groupId = "${spring.application.name}-periodo-abierto")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        boolean nuevo = avisar.abrir(evento);
        BITACORA.info("periodo {} abierto (evento {}), nuevo={}", evento.periodoId(), evento.eventoId(), nuevo);
    }

    static PeriodoAbierto leer(ConsumerRecord<String, String> registro) {
        var cuerpo = LecturaDelSobre.cuerpo(registro);
        var importe = cuerpo.path("cupos").path(0).path("montoEsperado");
        try {
            return new PeriodoAbierto(
                    LecturaDelSobre.cabecera(registro, "event_id"),
                    LecturaDelSobre.cabecera(registro, "correlation_id"),
                    LecturaDelSobre.uuid(cuerpo, "periodoId"),
                    Moneda.valueOf(LecturaDelSobre.texto(importe, "moneda")).name(),
                    LocalDate.parse(LecturaDelSobre.texto(cuerpo, "fechaLimitePago")));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("fechaLimitePago no se puede leer", ilegible);
        }
    }
}
