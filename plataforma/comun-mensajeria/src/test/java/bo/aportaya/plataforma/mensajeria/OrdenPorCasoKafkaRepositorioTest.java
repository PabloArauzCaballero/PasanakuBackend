package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jooq.Field;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/** 166 · el orden por caso visto desde el topico, con broker y base de verdad. El aviso que falla es uno que Kafka rechaza. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class OrdenPorCasoKafkaRepositorioTest extends BaseDePruebaMensajeria {

    private static final Table<?> EVENTOS = DSL.table(DSL.name(ESQUEMA, "evento_dominio"));
    private static final int TOPE_CHICO = 2_000, TOPE_GRANDE = 1_000_000;

    /** Un topico por prueba: cada una lee solo lo suyo. El tipo de un evento no admite digitos. */
    private final String tipo =
            "nucleo_financiero.orden_" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");

    private final UUID caso = UUID.randomUUID();
    private final UUID otroCaso = UUID.randomUUID();
    private final List<DefaultKafkaProducerFactory<String, String>> productores = new ArrayList<>();

    /** Un mensaje tal como lo ve quien consume. */
    private record Llegado(UUID evento, String caso, String marca) {}

    @BeforeEach
    void crearElTopico() throws Exception {
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", servidores()))) {
            admin.createTopics(List.of(new NewTopic("aportaya." + tipo, 3, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
    }

    @AfterEach
    void cerrarProductores() {
        productores.forEach(DefaultKafkaProducerFactory::destroy);
    }

    private static String servidores() {
        return BaseDePrueba.kafka().getBootstrapServers();
    }

    private UUID emitir(UUID agregado, String marca, int relleno) {
        new Outbox(ESQUEMA)
                .emitir(
                        dsl,
                        new EventoDominio(
                                tipo,
                                "prueba",
                                agregado,
                                Map.of("n", marca, "relleno", "x".repeat(relleno)),
                                UUID.randomUUID()));
        return dsl.fetchOne(
                        "SELECT id FROM {0} WHERE tipo = {1} AND payload->>'n' = {2}",
                        EVENTOS, DSL.val(tipo), DSL.val(marca))
                .get(0, UUID.class);
    }

    private Relevo relevo(int topeDeKafka, Duration espera) {
        var fabrica = new DefaultKafkaProducerFactory<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                servidores(),
                ProducerConfig.MAX_REQUEST_SIZE_CONFIG,
                topeDeKafka,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class));
        productores.add(fabrica);
        return new Relevo(
                ESQUEMA,
                dsl,
                new KafkaTemplate<>(fabrica),
                new SimpleMeterRegistry(),
                3,
                espera,
                Duration.ofMinutes(5),
                Duration.ofSeconds(10));
    }

    private void dejarEn(UUID id, Map<String, ?> cambios) {
        dsl.update(EVENTOS)
                .set(cambios)
                .where(DSL.field("id", UUID.class).eq(id))
                .execute();
    }

    private static Field<OffsetDateTime> hace(int minutos) {
        return DSL.field("now() - make_interval(mins => {0})", OffsetDateTime.class, DSL.val(minutos));
    }

    /** Todo lo que hay en el topico, en el orden de cada particion. Lee hasta el final: no espera un tiempo fijo. */
    private List<Llegado> enElTopico() {
        List<Llegado> llegados = new ArrayList<>();
        try (var consumidor = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, servidores(),
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
            var particiones = consumidor.partitionsFor("aportaya." + tipo).stream()
                    .map(p -> new TopicPartition(p.topic(), p.partition()))
                    .toList();
            consumidor.assign(particiones);
            consumidor.seekToBeginning(particiones);
            var finales = consumidor.endOffsets(particiones);
            while (particiones.stream().anyMatch(p -> consumidor.position(p) < finales.get(p))) {
                for (var r : consumidor.poll(Duration.ofMillis(200))) {
                    llegados.add(new Llegado(
                            UUID.fromString(new String(
                                    r.headers().lastHeader("event_id").value(), StandardCharsets.UTF_8)),
                            r.key(),
                            r.value().replaceAll("(?s).*\"n\"\\s*:\\s*\"([^\"]+)\".*", "$1")));
                }
            }
        }
        return llegados;
    }

    private List<String> marcasDe(UUID agregado) {
        return enElTopico().stream()
                .filter(l -> l.caso().equals(agregado.toString()))
                .map(Llegado::marca)
                .toList();
    }

    @Test
    @DisplayName("un aviso que Kafka rechaza siempre retiene solo a su caso; corregida la causa, sale todo en orden")
    void elQueSiempreFallaNoFrenaALosDemas() {
        UUID grande = emitir(caso, "iniciada", TOPE_CHICO * 2);
        emitir(caso, "aprobada", 0);
        for (int i = 1; i <= 5; i++) {
            emitir(otroCaso, "otro-" + i, 0);
        }
        var conTopeChico = relevo(TOPE_CHICO, Duration.ofMillis(1));

        // Mas vueltas que intentos: queda FALLIDO y aun asi retiene.
        for (int i = 0; i < 8; i++) {
            dejarEn(grande, Map.of("proximo_intento_en", hace(0)));
            conTopeChico.relevar();
        }

        assertThat(filaDe(grande).get("estado")).isEqualTo("FALLIDO");
        assertThat(marcasDe(otroCaso)).containsExactly("otro-1", "otro-2", "otro-3", "otro-4", "otro-5");
        assertThat(marcasDe(caso)).as("nada de ese caso se adelanta").isEmpty();

        // No se pierde: el barrido lo devuelve a la espera y con la causa corregida sale primero.
        dejarEn(grande, Map.of("ocurrido_en", hace(10)));
        var corregido = relevo(TOPE_GRANDE, Duration.ofMillis(1));
        corregido.rescatarFallidos();
        corregido.relevar();
        assertThat(marcasDe(caso)).containsExactly("iniciada", "aprobada");
    }

    @Test
    @DisplayName(
            "mensaje repetido: el relevo murio despues de enviar; se repite con el mismo id, en orden, y se aplica una vez")
    void elRepetidoSeAplicaUnaVez() {
        UUID primero = emitir(caso, "iniciada", 0);
        emitir(caso, "aprobada", 0);
        var relevo = relevo(TOPE_GRANDE, Duration.ofMillis(1));
        relevo.relevar();
        // Como si el proceso hubiera muerto entre el envio y la marca, hace mas de lo que dura un tomado.
        dejarEn(primero, Map.of("estado", "TOMADO", "tomado_en", hace(10)));
        emitir(caso, "cerrada", 0);

        relevo.relevar();

        var llegados = enElTopico();
        assertThat(llegados).extracting(Llegado::marca).containsExactly("iniciada", "aprobada", "iniciada", "cerrada");
        var consumidos = new Consumidos(ESQUEMA);
        String quien = "prueba-" + UUID.randomUUID();
        assertThat(llegados.stream()
                        .filter(l -> consumidos.registrar(dsl, l.evento(), quien))
                        .map(Llegado::marca))
                .containsExactly("iniciada", "aprobada", "cerrada");
    }

    @Test
    @DisplayName("fuera de orden: lo que se escribio despues con fecha anterior sale antes que lo posterior de su caso")
    void loEscritoFueraDeOrdenSaleEnOrden() {
        emitir(caso, "tercera", 0);
        UUID segunda = emitir(caso, "segunda", 0);
        UUID primera = emitir(caso, "primera", 0);
        dejarEn(segunda, Map.of("ocurrido_en", hace(1)));
        dejarEn(primera, Map.of("ocurrido_en", hace(2)));

        relevo(TOPE_GRANDE, Duration.ofMillis(1)).relevar();

        assertThat(marcasDe(caso)).containsExactly("primera", "segunda", "tercera");
    }

    @Test
    @DisplayName(
            "despliegue: la cola que dejo la version anterior (en espera, tomada y fallida) sale entera y en orden")
    void loQueQuedoEnVueloAlDesplegar() {
        UUID trabado = emitir(caso, "a1", 0);
        emitir(caso, "a2", 0);
        UUID enElAire = emitir(otroCaso, "b1", 0);
        emitir(otroCaso, "b2", 0);
        UUID fallido = emitir(new UUID(1, 1), "c1", 0);
        emitir(new UUID(1, 1), "c2", 0);
        dejarEn(trabado, Map.of("intentos", 2, "ultimo_error", "corte", "proximo_intento_en", hace(-1)));
        dejarEn(enElAire, Map.of("estado", "TOMADO", "tomado_en", hace(0), "tomado_por", "relevo-anterior"));
        dejarEn(fallido, Map.of("estado", "FALLIDO", "intentos", 10, "ocurrido_en", hace(10)));
        var nuevo = relevo(TOPE_GRANDE, Duration.ofMillis(1));

        nuevo.relevar();
        assertThat(enElTopico()).as("cada caso espera a su primero").isEmpty();

        dejarEn(trabado, Map.of("proximo_intento_en", hace(0)));
        dejarEn(enElAire, Map.of("tomado_en", hace(6)));
        nuevo.rescatarFallidos();
        nuevo.relevar();

        assertThat(marcasDe(caso)).containsExactly("a1", "a2");
        assertThat(marcasDe(otroCaso)).containsExactly("b1", "b2");
        assertThat(marcasDe(new UUID(1, 1))).containsExactly("c1", "c2");
    }

    @Test
    @DisplayName(
            "dos replicas contra el mismo broker, con avisos que entran mientras publican: nada se cruza ni se repite")
    void dosReplicas() throws Exception {
        int casos = 15;
        int porCaso = 8;
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(3);
        try {
            List<Future<?>> corridas = new ArrayList<>();
            corridas.add(hilos.submit(() -> {
                largada.await();
                for (int n = 0; n < porCaso; n++) {
                    for (int c = 0; c < casos; c++) {
                        emitir(new UUID(9, c), c + "-" + n, 0);
                    }
                }
                return null;
            }));
            for (int r = 0; r < 2; r++) {
                var replica = relevo(TOPE_GRANDE, Duration.ofMillis(1));
                corridas.add(hilos.submit(() -> {
                    largada.await();
                    while (!corridas.getFirst().isDone() || quedanSinSalir() > 0) {
                        replica.relevar();
                    }
                    return null;
                }));
            }
            largada.countDown();
            for (var corrida : corridas) {
                corrida.get(90, TimeUnit.SECONDS);
            }
        } finally {
            hilos.shutdownNow();
        }

        Map<String, List<String>> porClave = new HashMap<>();
        enElTopico().forEach(l -> porClave.computeIfAbsent(l.caso(), k -> new ArrayList<>())
                .add(l.marca()));
        assertThat(porClave).hasSize(casos);
        porClave.forEach(
                (clave, marcas) -> assertThat(marcas).as(clave).isSorted().hasSize(porCaso));
    }

    private int quedanSinSalir() {
        return dsl.fetchCount(DSL.selectOne().from(EVENTOS).where("estado <> 'PUBLICADO'"));
    }
}
