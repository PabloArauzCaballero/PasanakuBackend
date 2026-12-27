package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio.Aviso;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link FrenoDelNegocio}: {@code publicidad.socio_frenado} y {@code publicidad.socio_liberado}. Son dos
 * colas, asi que pueden llegar cruzados: decide la {@code version}, no el orden de llegada.
 */
@Component
public class ConsumidorDeFrenosDeSociosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeFrenosDeSociosKafka.class);

    private final FrenoDelNegocio frenos;

    public ConsumidorDeFrenosDeSociosKafka(FrenoDelNegocio frenos) {
        this.frenos = frenos;
    }

    @KafkaListener(topics = "aportaya.publicidad.socio_frenado", groupId = "${spring.application.name}-frenos")
    public void alFrenar(ConsumerRecord<String, String> registro) {
        aplicar(leer(registro, true));
    }

    @KafkaListener(topics = "aportaya.publicidad.socio_liberado", groupId = "${spring.application.name}-frenos")
    public void alLiberar(ConsumerRecord<String, String> registro) {
        aplicar(leer(registro, false));
    }

    private void aplicar(Aviso aviso) {
        // Ni el negocio ni si se frena o se libera: el estado de cumplimiento no va al log.
        BITACORA.info("aviso de negocio {} -> {}", aviso.eventoId(), frenos.aplicar(aviso));
    }

    static Aviso leer(ConsumerRecord<String, String> registro, boolean frenado) {
        var sobre = SobreDeEvento.de(registro);
        return new Aviso(
                sobre.eventoId(),
                sobre.correlationId(),
                sobre.uuid("socioId"),
                new Freno(frenado, Long.parseLong(sobre.texto("version"))));
    }
}
