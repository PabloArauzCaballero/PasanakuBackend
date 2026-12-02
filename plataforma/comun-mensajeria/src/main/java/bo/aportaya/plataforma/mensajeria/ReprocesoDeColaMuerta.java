package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * B-13 · vuelve a mandar al topico original lo que quedo en su cola muerta, una vez corregida la causa.
 *
 * <p>Lee {@code <topico>.DLT} con un grupo de consumo propio ({@code reproceso-<topico>}): cada mensaje muerto se
 * reprocesa UNA vez, porque el offset del grupo avanza solo despues de republicar. Republica con la misma clave, el
 * mismo cuerpo y las cabeceras del evento ({@code event_id}, {@code correlation_id}, {@code trace_id}...), sin las
 * {@code kafka_dlt-*} que agrego Spring. Como todo consumidor de la casa es idempotente por {@code event_id}
 * ({@code evento_consumido}), reprocesar algo que ya habia entrado no duplica el efecto.
 *
 * <p>No decide CUANDO: lo invoca operaciones (runbook). Reprocesar con la causa sin corregir solo lo devuelve a la DLT.
 */
public class ReprocesoDeColaMuerta {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReprocesoDeColaMuerta.class);
    private static final Duration ESPERA_DE_LECTURA = Duration.ofSeconds(2);

    private final KafkaTemplate<Object, Object> kafka;
    private final ConsumerFactory<?, ?> consumidores;

    @SuppressWarnings("unchecked")
    public ReprocesoDeColaMuerta(KafkaTemplate<?, ?> kafka, ConsumerFactory<?, ?> consumidores) {
        // La plantilla reenvia el registro tal cual lo leyo (claves y valores ya serializados por el mismo par).
        this.kafka = (KafkaTemplate<Object, Object>) kafka;
        this.consumidores = consumidores;
    }

    /**
     * @param topicoOriginal el topico de negocio (sin {@code .DLT}).
     * @return cuantos mensajes se republicaron.
     */
    public int reprocesar(String topicoOriginal, Duration tope) throws Exception {
        String muerta = topicoOriginal + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
        var propiedades = new java.util.Properties();
        propiedades.put(ConsumerConfig.GROUP_ID_CONFIG, "reproceso-" + topicoOriginal);
        propiedades.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        propiedades.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        int republicados = 0;
        long hasta = System.nanoTime() + tope.toNanos();
        try (var lector = consumidores.createConsumer("reproceso-" + topicoOriginal, null, null, propiedades)) {
            lector.subscribe(List.of(muerta));
            boolean vacio = false;
            while (!vacio && System.nanoTime() < hasta) {
                var lote = lector.poll(ESPERA_DE_LECTURA);
                // Vacio despues de tener asignacion = no queda nada; antes de la asignacion, se sigue esperando.
                vacio = lote.isEmpty() && !lector.assignment().isEmpty();
                for (ConsumerRecord<?, ?> muerto : lote) {
                    var nuevo = new ProducerRecord<Object, Object>(topicoOriginal, muerto.key(), muerto.value());
                    for (Header h : muerto.headers()) {
                        if (!h.key().startsWith("kafka_dlt-")) {
                            nuevo.headers().add(h);
                        }
                    }
                    kafka.send(nuevo).get(30, TimeUnit.SECONDS);
                    republicados++;
                }
                lector.commitSync();
            }
        }
        BITACORA.info("reproceso de {}: {} mensaje(s) republicados en {}", muerta, republicados, topicoOriginal);
        return republicados;
    }
}
