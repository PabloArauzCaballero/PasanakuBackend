package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeDatosPedidosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ControlesEnListasRepositorio.TodaviaSinAnotar;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.MessageListener;

/**
 * Condicion 168 · cumplimiento resuelve una coincidencia antes de que publicidad la haya anotado. El aviso no se da por
 * atendido: se reintenta y, si el control nunca aparece, queda en la cola de fallos. PostgreSQL y Kafka reales.
 */
class CU143AvisoAntesDelControlTest extends BaseDeSocios {

    private final ConsumidorDeCribadosKafka consumidor =
            new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());

    private static String cuerpo(UUID socio, UUID cribado, String resultado) {
        return "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"%s\",\"resueltoPor\":\"%s\"}"
                .formatted(cribado, socio, resultado, usuario());
    }

    /** Un alta a la que solo le falta pedir el control; {@code clave} ya tiene asignado su cribado en cumplimiento. */
    private UUID sinCribar(UUID operador, String clave, UUID cribado) {
        UUID socio = socioNuevo();
        UUID rep = usuario();
        identidad.niveles.put(rep, "INTERMEDIO");
        designar(socio, rep, sesionDe(operador));
        cumplimiento.porClave.put(
                clave,
                new bo.aportaya.publicidad.socios.dominio.CribadoDeCumplimiento.Cribado(
                        cribado, "COINCIDENCIA_POTENCIAL", false));
        return socio;
    }

    private static String resultado(UUID socio) {
        return uno(
                "SELECT estado || ':' || coalesce(resultado_cribado, '-') FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?",
                socio);
    }

    private static int atendidos(UUID evento) {
        return contar("SELECT count(*) FROM publicidad.evento_consumido WHERE id_evento = ?", evento);
    }

    private static int controles(UUID cribado) {
        return contar("SELECT count(*) FROM publicidad.cribado_de_socio WHERE cribado_id = ?", cribado);
    }

    @Test
    @DisplayName(
            "fuera de orden: el aviso que llega antes no se da por atendido ni inventa el control; después de anotarlo se "
                    + "aplica una vez, y repetido no cambia nada")
    void llegaAntes() {
        UUID operador = usuario();
        UUID cribado = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        UUID socio = sinCribar(operador, clave, cribado);
        UUID evento = UUID.randomUUID();
        String aviso = cuerpo(socio, cribado, "DESCARTADA");
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> consumidor.procesar(evento, UUID.randomUUID(), aviso))
                    .isInstanceOf(TodaviaSinAnotar.class);
        }
        assertThat(atendidos(evento)).isZero();
        assertThat(controles(cribado)).isZero();
        cribar(socio, clave, sesionDe(operador));
        assertThat(resultado(socio)).isEqualTo("OBSERVADO:COINCIDENCIA_POTENCIAL");
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), aviso)).isTrue();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), aviso)).isFalse();
        assertThat(consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), aviso))
                .isFalse();
        assertThat(resultado(socio)).isEqualTo("EN_REVISION:DESCARTADA");
        assertThat(controles(cribado)).isEqualTo(1);
    }

    @Test
    @DisplayName("fuera de orden: el aviso sobre el representante anterior se atiende sin tocar el expediente")
    void viejoDeOtroRepresentante() {
        UUID operador = usuario();
        UUID cribado = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        UUID socio = sinCribar(operador, clave, cribado);
        cribar(socio, clave, sesionDe(operador));
        UUID otro = usuario();
        identidad.niveles.put(otro, "INTERMEDIO");
        designar(socio, otro, sesionDe(operador));
        String antes = resultado(socio);
        UUID evento = UUID.randomUUID();
        consumidor.procesar(evento, UUID.randomUUID(), cuerpo(socio, cribado, "DESCARTADA"));
        assertThat(atendidos(evento)).isEqualTo(1);
        assertThat(resultado(socio)).isEqualTo(antes).endsWith(":-");
    }

    @Test
    @DisplayName("concurrencia: con el control anotándose en ese momento, el aviso espera y se aplica una vez")
    void aLaVez() throws Exception {
        UUID operador = usuario();
        UUID cribado = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        UUID socio = sinCribar(operador, clave, cribado);
        UUID evento = UUID.randomUUID();
        String aviso = cuerpo(socio, cribado, "CONFIRMADA");
        var bloqueado = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(3)) {
            // Con el expediente tomado, el control queda escrito y sin confirmar: esa es la ventana.
            var candado = hilos.submit(() -> fixtura.transaction(t -> {
                t.dsl()
                        .execute(
                                "SELECT 1 FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ? FOR UPDATE",
                                socio);
                bloqueado.countDown();
                esperar(soltar);
            }));
            esperar(bloqueado);
            var pedido = hilos.submit(() -> cribar(socio, clave, sesionDe(operador)));
            while (contar("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == 0) {
                Thread.onSpinWait();
            }
            // El aviso espera a que ese control termine de anotarse, y recien ahi se aplica.
            var aplicado = hilos.submit(() -> consumidor.procesar(evento, UUID.randomUUID(), aviso));
            while (contar("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'") < 2) {
                Thread.onSpinWait();
            }
            soltar.countDown();
            candado.get(30, TimeUnit.SECONDS);
            pedido.get(30, TimeUnit.SECONDS);
            assertThat(aplicado.get(30, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(contar("SELECT count(*) FROM publicidad.coincidencia_por_aclarar WHERE cribado_id = ?", cribado))
                .isZero();
        assertThat(resultado(socio)).isEqualTo("OBSERVADO:CONFIRMADA");
    }

    @Test
    @DisplayName("fuera de orden: un pedido de datos que llega antes que el control tampoco se pierde")
    void pedidoDeDatosAntes() {
        UUID operador = usuario();
        UUID cribado = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        UUID socio = sinCribar(operador, clave, cribado);
        var pedidos = new ConsumidorDeDatosPedidosKafka(
                datos, new CoincidenciasRepositorio(), controlesRepo, transacciones, Reloj.delSistema());
        String pedido =
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"datos\":[\"DOMICILIO\"]}".formatted(cribado, socio);
        UUID evento = UUID.randomUUID();
        assertThatThrownBy(() -> pedidos.procesar(evento, UUID.randomUUID(), pedido))
                .isInstanceOf(TodaviaSinAnotar.class);
        assertThat(atendidos(evento)).isZero();
        cribar(socio, clave, sesionDe(operador));
        assertThat(pedidos.procesar(evento, UUID.randomUUID(), pedido)).isTrue();
    }

    @Test
    @DisplayName(
            "fuera de orden con Kafka real: el que llega antes se aplica al reintentar, y el que nunca aparece queda en la "
                    + "cola de fallos sin frenar a los demás")
    void conKafka() throws Exception {
        UUID operador = usuario();
        UUID cribado = UUID.randomUUID();
        String clave = UUID.randomUUID().toString();
        UUID socio = sinCribar(operador, clave, cribado);
        String tema = "prueba.cribado_resuelto." + UUID.randomUUID();
        String servidores = BaseDePrueba.kafka().getBootstrapServers();
        try (var admin = Admin.create(Map.<String, Object>of("bootstrap.servers", servidores))) {
            admin.createTopics(List.of(new NewTopic(tema, 1, (short) 1), new NewTopic(tema + ".DLT", 1, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
        var productor = new DefaultKafkaProducerFactory<String, String>(
                Map.of("bootstrap.servers", servidores), new StringSerializer(), new StringSerializer());
        var kafka = new KafkaTemplate<>(productor);
        var consumidores = new DefaultKafkaConsumerFactory<String, String>(
                Map.of(
                        "bootstrap.servers",
                        servidores,
                        "group.id",
                        tema,
                        "auto.offset.reset",
                        "earliest",
                        "enable.auto.commit",
                        false),
                new StringDeserializer(),
                new StringDeserializer());
        kafka.setConsumerFactory(consumidores);
        var intentos = new AtomicInteger();
        var propiedades = new ContainerProperties(tema);
        propiedades.setMessageListener((MessageListener<String, String>) r -> {
            if (r.value().contains(cribado.toString()) && intentos.incrementAndGet() == 2) {
                cribar(
                        socio,
                        clave,
                        sesionDe(operador)); // publicidad termina de anotarlo entre un intento y el siguiente
            }
            consumidor.alRecibir(r);
        });
        var contenedor = new ConcurrentMessageListenerContainer<>(consumidores, propiedades);
        // El manejador de la casa, con esperas cortas: mismo tope y misma cola de fallos que en produccion.
        contenedor.setCommonErrorHandler(new ConfiguracionMensajeria()
                .manejadorDeErroresKafka(
                        kafka,
                        new StaticListableBeanFactory()
                                .getBeanProvider(io.micrometer.core.instrument.MeterRegistry.class),
                        3,
                        Duration.ofMillis(50),
                        Duration.ofMillis(200)));
        UUID nunca = UUID.randomUUID();
        UUID eventoPerdido = UUID.randomUUID();
        UUID eventoBueno = UUID.randomUUID();
        kafka.send(registro(tema, eventoPerdido, cuerpo(socio, nunca, "CONFIRMADA")))
                .get(30, TimeUnit.SECONDS);
        kafka.send(registro(tema, eventoBueno, cuerpo(socio, cribado, "DESCARTADA")))
                .get(30, TimeUnit.SECONDS);
        contenedor.start();
        try {
            var apartado = kafka.receive(tema + ".DLT", 0, 0, Duration.ofSeconds(60));
            assertThat(apartado).isNotNull();
            assertThat(apartado.value()).contains(nunca.toString());
            assertThat(new String(apartado.headers().lastHeader("event_id").value(), StandardCharsets.UTF_8))
                    .isEqualTo(eventoPerdido.toString());
            long tope = System.nanoTime() + Duration.ofSeconds(60).toNanos();
            while (atendidos(eventoBueno) == 0 && System.nanoTime() < tope) {
                Thread.onSpinWait();
            }
        } finally {
            contenedor.stop();
            productor.destroy();
        }
        assertThat(atendidos(eventoPerdido)).isZero();
        assertThat(controles(nunca)).isZero();
        // El control aplicado salio limpio, pero la confirmada que nunca aparecio frena al negocio.
        assertThat(resultado(socio)).isEqualTo("OBSERVADO:DESCARTADA");
        assertThat(frenado(socio)).isTrue();
        assertThat(intentos).hasValue(2);
    }

    private static ProducerRecord<String, String> registro(String tema, UUID evento, String cuerpo) {
        var r = new ProducerRecord<String, String>(tema, cuerpo);
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
