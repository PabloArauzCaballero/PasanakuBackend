package bo.aportaya.plataforma.mensajeria.hilos;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Un servicio minimo como los de verdad: HTTP, salud, outbox con su relevo y varios oyentes de Kafka. Corre en su
 * PROPIA JVM ({@link ProcesoDeEnsayo}) porque el numero de portadores de hilos virtuales y la resolucion de nombres
 * solo se fijan al arrancar la maquina virtual.
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@Import({ServicioDeEnsayo.Api.class, ServicioDeEnsayo.Oyentes.class})
public class ServicioDeEnsayo {

    static final String TEMA_DEL_OUTBOX = "aportaya.nucleo_financiero.evento_de_prueba";

    /** event_id -> veces que llego. Es lo que permite afirmar «ni perdido ni duplicado». */
    static final Map<String, AtomicInteger> RECIBIDOS = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        SpringApplication.run(ServicioDeEnsayo.class, args);
    }

    @RestController
    static class Api {
        @GetMapping("/ping")
        String ping() {
            return Thread.currentThread().isVirtual() ? "virtual" : "plataforma";
        }

        @GetMapping("/recibidos")
        Map<String, Integer> recibidos() {
            Map<String, Integer> copia = new ConcurrentHashMap<>();
            RECIBIDOS.forEach((id, veces) -> copia.put(id, veces.get()));
            return copia;
        }
    }

    static class Oyentes {
        @KafkaListener(topics = TEMA_DEL_OUTBOX, groupId = "ensayo-outbox")
        void delOutbox(ConsumerRecord<String, String> registro) {
            Header id = registro.headers().lastHeader("event_id");
            RECIBIDOS
                    .computeIfAbsent(new String(id.value(), StandardCharsets.UTF_8), k -> new AtomicInteger())
                    .incrementAndGet();
        }

        @KafkaListener(topics = "ensayo.uno", groupId = "ensayo-uno")
        void uno(String mensaje) {}

        @KafkaListener(topics = "ensayo.dos", groupId = "ensayo-dos")
        void dos(String mensaje) {}

        @KafkaListener(topics = "ensayo.tres", groupId = "ensayo-tres")
        void tres(String mensaje) {}

        @KafkaListener(topics = "ensayo.cuatro", groupId = "ensayo-cuatro")
        void cuatro(String mensaje) {}

        @KafkaListener(topics = "ensayo.cinco", groupId = "ensayo-cinco")
        void cinco(String mensaje) {}

        @KafkaListener(topics = "ensayo.seis", groupId = "ensayo-seis")
        void seis(String mensaje) {}

        @KafkaListener(topics = "ensayo.siete", groupId = "ensayo-siete")
        void siete(String mensaje) {}
    }
}
