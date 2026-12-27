package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * B-13 · vuelve a mandar al topico original lo que quedo en su cola muerta, una vez corregida la causa.
 *
 * <p>Lee {@code <topico>.DLT} con un grupo de consumo propio ({@code reproceso-<topico>}) y republica con la misma clave,
 * el mismo cuerpo y las cabeceras del evento ({@code event_id}, {@code correlation_id}, {@code trace_id}...), sin las
 * {@code kafka_dlt-*} que agrego Spring. Todo consumidor de la casa es idempotente por {@code event_id}
 * ({@code evento_consumido}): reprocesar algo que ya habia entrado no duplica el efecto.
 *
 * <p><b>Acotado (R12-12, REV-12):</b> si la causa NO esta corregida, lo republicado vuelve a caer en la misma DLT.
 * Antes, la misma corrida lo releia y lo republicaba sin fin (13 175 veces en 30 s). Ahora:
 * <ul>
 *   <li>al empezar se fija el offset final de cada particion de la DLT y la corrida no pasa de ahi: lo que cae durante
 *       la corrida queda para la proxima;
 *   <li>cada republicacion suma la cabecera {@value #CABECERA_REPROCESOS}; un mensaje que ya llego al tope NO se
 *       republica: queda «estacionado» en la DLT (se cuenta en {@code aportaya.kafka.cola_muerta.estacionado} y se
 *       registra), para que una persona lo mire.
 * </ul>
 *
 * <p>No decide CUANDO: lo invoca operaciones (runbook {@code docs/operacion/reproceso-cola-muerta.md}).
 */
public class ReprocesoDeColaMuerta {

    public static final String CABECERA_REPROCESOS = "aportaya_reprocesos";
    static final String METRICA_ESTACIONADO = "aportaya.kafka.cola_muerta.estacionado";
    private static final Logger BITACORA = LoggerFactory.getLogger(ReprocesoDeColaMuerta.class);
    private static final Duration ESPERA_DE_LECTURA = Duration.ofSeconds(2);

    private final KafkaTemplate<Object, Object> kafka;
    private final ConsumerFactory<?, ?> consumidores;
    private final int topeDeReprocesos;
    private final MeterRegistry metricas;

    @SuppressWarnings("unchecked")
    public ReprocesoDeColaMuerta(
            KafkaTemplate<?, ?> kafka,
            ConsumerFactory<?, ?> consumidores,
            int topeDeReprocesos,
            MeterRegistry metricas) {
        // La plantilla reenvia el registro tal cual lo leyo (claves y valores ya serializados por el mismo par).
        this.kafka = (KafkaTemplate<Object, Object>) kafka;
        this.consumidores = consumidores;
        this.topeDeReprocesos = topeDeReprocesos;
        this.metricas = metricas;
    }

    /** Lo que hizo una corrida: cuantos se republicaron y cuantos quedaron estacionados por el tope. */
    public record Resultado(int republicados, int estacionados) {}

    /**
     * @param topicoOriginal el topico de negocio (sin {@code .DLT}).
     * @param tope tiempo maximo de la corrida.
     */
    public Resultado reprocesar(String topicoOriginal, Duration tope) throws Exception {
        String muerta = topicoOriginal + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
        var propiedades = new java.util.Properties();
        propiedades.put(ConsumerConfig.GROUP_ID_CONFIG, "reproceso-" + topicoOriginal);
        propiedades.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        propiedades.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        int republicados = 0;
        int estacionados = 0;
        long hasta = System.nanoTime() + tope.toNanos();
        try (var lector = consumidores.createConsumer("reproceso-" + topicoOriginal, null, null, propiedades)) {
            List<TopicPartition> particiones = lector.partitionsFor(muerta).stream()
                    .map(p -> new TopicPartition(muerta, p.partition()))
                    .toList();
            lector.assign(particiones);
            // El limite de ESTA corrida: lo que caiga en la DLT mientras tanto queda para la proxima.
            Map<TopicPartition, Long> fin = lector.endOffsets(particiones);
            while (!alcanzado(lector, fin) && System.nanoTime() < hasta) {
                for (ConsumerRecord<?, ?> muerto : lector.poll(ESPERA_DE_LECTURA)) {
                    if (muerto.offset() >= fin.get(new TopicPartition(muerto.topic(), muerto.partition()))) {
                        continue;
                    }
                    int veces = reprocesos(muerto);
                    if (veces >= topeDeReprocesos) {
                        estacionados++;
                        estacionar(muerto, veces);
                        continue;
                    }
                    var nuevo = new ProducerRecord<Object, Object>(topicoOriginal, muerto.key(), muerto.value());
                    for (Header h : muerto.headers()) {
                        if (!h.key().startsWith("kafka_dlt-") && !h.key().equals(CABECERA_REPROCESOS)) {
                            nuevo.headers().add(h);
                        }
                    }
                    nuevo.headers()
                            .add(CABECERA_REPROCESOS, String.valueOf(veces + 1).getBytes(StandardCharsets.UTF_8));
                    kafka.send(nuevo).get(30, TimeUnit.SECONDS);
                    republicados++;
                }
                lector.commitSync(confirmable(lector, fin));
            }
        }
        BITACORA.info(
                "reproceso de {}: {} republicado(s) en {}, {} estacionado(s) por el tope de {}",
                muerta,
                republicados,
                topicoOriginal,
                estacionados,
                topeDeReprocesos);
        return new Resultado(republicados, estacionados);
    }

    /** Lo leido de cada particion, sin pasar del limite de la corrida: lo que cayo despues no se republico. */
    private static Map<TopicPartition, OffsetAndMetadata> confirmable(
            org.apache.kafka.clients.consumer.Consumer<?, ?> lector, Map<TopicPartition, Long> fin) {
        Map<TopicPartition, OffsetAndMetadata> hasta = new HashMap<>();
        fin.forEach((p, limite) -> hasta.put(p, new OffsetAndMetadata(Math.min(lector.position(p), limite))));
        return hasta;
    }

    private static boolean alcanzado(
            org.apache.kafka.clients.consumer.Consumer<?, ?> lector, Map<TopicPartition, Long> fin) {
        return fin.entrySet().stream().allMatch(e -> lector.position(e.getKey()) >= e.getValue());
    }

    static int reprocesos(ConsumerRecord<?, ?> registro) {
        Header h = registro.headers().lastHeader(CABECERA_REPROCESOS);
        if (h == null) {
            return 0;
        }
        try {
            return Integer.parseInt(new String(h.value(), StandardCharsets.UTF_8).trim());
        } catch (NumberFormatException ilegible) {
            // Una cabecera rota no habilita reprocesos infinitos: se trata como al tope.
            return Integer.MAX_VALUE;
        }
    }

    private void estacionar(ConsumerRecord<?, ?> muerto, int veces) {
        BITACORA.warn(
                "reproceso: {} particion {} offset {} ya se reproceso {} vez/veces (tope {}): queda ESTACIONADO en la"
                        + " cola muerta para revision manual",
                muerto.topic(),
                muerto.partition(),
                muerto.offset(),
                veces == Integer.MAX_VALUE ? "?" : veces,
                topeDeReprocesos);
        if (metricas != null) {
            Counter.builder(METRICA_ESTACIONADO)
                    .description("Mensajes de la cola muerta que llegaron al tope de reprocesos y no se republican")
                    .tag("topico", muerto.topic())
                    .register(metricas)
                    .increment();
        }
    }
}
