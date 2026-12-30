package bo.aportaya.plataforma.mensajeria;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.core.ConsumerFactory;

/**
 * CU-191 · que hay en las colas muertas, SIN el cuerpo de los mensajes (puede llevar importes y personas, regla 90.2).
 *
 * <p>Lee con el mismo grupo que {@link ReprocesoDeColaMuerta} pero sin confirmar nada: lo que esta despues de lo
 * confirmado esta pendiente; lo de antes ya se republico, salvo lo que llego al tope y quedo estacionado.
 */
public class LectorDeColasMuertas {

    private static final Duration ESPERA = Duration.ofMillis(500);
    private static final Duration PLAZO = Duration.ofSeconds(10);

    public enum Situacion {
        PENDIENTE,
        ESTACIONADO
    }

    /** {@code eventoId} y {@code causa} pueden faltar; {@code causa} es el nombre de la CLASE del error. */
    public record MensajeMuerto(
            String topico,
            int particion,
            long posicion,
            String eventoId,
            String causa,
            Instant cayo,
            int reprocesos,
            Situacion situacion) {}

    private final ConsumerFactory<?, ?> consumidores;
    private final int topeDeReprocesos;

    private final int ultimosPorParticion;
    private final Duration plazoDeLectura;

    /** {@code ultimosPorParticion}: la bandeja es para atender, no para archivar. */
    public LectorDeColasMuertas(ConsumerFactory<?, ?> consumidores, int topeDeReprocesos, int ultimosPorParticion) {
        this(consumidores, topeDeReprocesos, ultimosPorParticion, PLAZO);
    }

    LectorDeColasMuertas(
            ConsumerFactory<?, ?> consumidores, int topeDeReprocesos, int ultimosPorParticion, Duration plazo) {
        this.plazoDeLectura = plazo;
        this.ultimosPorParticion = ultimosPorParticion;
        this.consumidores = consumidores;
        this.topeDeReprocesos = topeDeReprocesos;
    }

    /**
     * {@code recortada}: no se miro todo. Alguna particion tiene mas de {@code ultimosPorParticion} registros (atendidos o
     * no), o la lectura se corto por tiempo: una lista vacia recortada no quiere decir que no haya pendientes.
     */
    public record Lectura(List<MensajeMuerto> mensajes, boolean recortada, int ultimosPorParticion) {}

    /** Lo pendiente y lo estacionado de todos los topicos de la casa, lo mas reciente primero. */
    public List<MensajeMuerto> listar() {
        return bandeja().mensajes();
    }

    public Lectura bandeja() {
        List<String> muertas;
        try (var explorador = consumidores.createConsumer("bandeja", null, null, new Properties())) {
            muertas = explorador.listTopics(PLAZO).keySet().stream()
                    .filter(t -> t.startsWith("aportaya.") && t.endsWith(ConfiguracionMensajeria.SUFIJO_COLA_MUERTA))
                    .sorted()
                    .toList();
        }
        List<MensajeMuerto> todos = new ArrayList<>();
        var recortada = new AtomicBoolean();
        for (String muerta : muertas) {
            String topico = muerta.substring(0, muerta.length() - ConfiguracionMensajeria.SUFIJO_COLA_MUERTA.length());
            todos.addAll(leer(topico, recortada));
        }
        todos.sort((a, b) -> b.cayo().compareTo(a.cayo()));
        return new Lectura(todos, recortada.get(), ultimosPorParticion);
    }

    /** Lo que espera atencion en la cola muerta de un topico de negocio. */
    public List<MensajeMuerto> de(String topico) {
        return leer(topico, new AtomicBoolean());
    }

    /** La bandeja de un solo topico, con su marca de recorte. */
    Lectura lectura(String topico) {
        var recortada = new AtomicBoolean();
        var mensajes = leer(topico, recortada);
        return new Lectura(mensajes, recortada.get(), ultimosPorParticion);
    }

    private List<MensajeMuerto> leer(String topico, AtomicBoolean recortada) {
        String muerta = topico + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
        String grupo = "reproceso-" + topico;
        var propiedades = new Properties();
        propiedades.put(ConsumerConfig.GROUP_ID_CONFIG, grupo);
        propiedades.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        List<MensajeMuerto> salida = new ArrayList<>();
        try (Consumer<?, ?> lector = consumidores.createConsumer(grupo, null, null, propiedades)) {
            var info = lector.listTopics(PLAZO).get(muerta);
            if (info == null) {
                return salida;
            }
            var particiones = info.stream()
                    .map(p -> new TopicPartition(muerta, p.partition()))
                    .toList();
            lector.assign(particiones);
            var fin = lector.endOffsets(particiones);
            var inicio = lector.beginningOffsets(particiones);
            var confirmado = lector.committed(java.util.Set.copyOf(particiones));
            if (particiones.stream().anyMatch(p -> fin.get(p) - inicio.get(p) > ultimosPorParticion)) {
                recortada.set(true);
            }
            particiones.forEach(p -> lector.seek(p, Math.max(inicio.get(p), fin.get(p) - ultimosPorParticion)));
            long hasta = System.nanoTime() + plazoDeLectura.toNanos();
            while (particiones.stream().anyMatch(p -> lector.position(p) < fin.get(p)) && System.nanoTime() < hasta) {
                for (ConsumerRecord<?, ?> r : lector.poll(ESPERA)) {
                    var p = new TopicPartition(r.topic(), r.partition());
                    int veces = ReprocesoDeColaMuerta.reprocesos(r);
                    var marca = confirmado.get(p);
                    boolean atendido = marca != null && r.offset() < marca.offset();
                    if (r.offset() >= fin.get(p) || (atendido && veces < topeDeReprocesos)) {
                        continue;
                    }
                    salida.add(new MensajeMuerto(
                            topico,
                            r.partition(),
                            r.offset(),
                            cabecera(r, "event_id"),
                            causa(r),
                            Instant.ofEpochMilli(r.timestamp()),
                            veces,
                            veces >= topeDeReprocesos ? Situacion.ESTACIONADO : Situacion.PENDIENTE));
                }
            }
            if (particiones.stream().anyMatch(p -> lector.position(p) < fin.get(p))) {
                recortada.set(true);
            }
        }
        return salida;
    }

    /** La causa de fondo si Spring la anoto; si no, la excepcion que la envuelve. */
    private static String causa(ConsumerRecord<?, ?> r) {
        String fondo = cabecera(r, "kafka_dlt-exception-cause-fqcn");
        return fondo != null ? fondo : cabecera(r, "kafka_dlt-exception-fqcn");
    }

    private static String cabecera(ConsumerRecord<?, ?> r, String nombre) {
        Header h = r.headers().lastHeader(nombre);
        return h == null || h.value() == null ? null : new String(h.value(), StandardCharsets.UTF_8);
    }
}
