package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.web.tiempo_real.ManejadorDelChat;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.socket.TextMessage;

/**
 * CU-153 · los limites del canal con una replica de configuracion CHICA (R0 de #642, hallazgos 3, 4, 5 y 7): 5 marcos
 * por segundo con rafaga de 10, revalidacion de la sesion cada 1 s, tolerancia de 1 s a la caida del puerto de acceso
 * y una cola de envio de 1 KB / 200 ms. L1 es DOBLE DECLARADO ({@link DoblesDeL1}). Datos SINTETICOS.
 */
class CU153SocketLimitesTest extends BaseDeSocket {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** Oculta el {@code @BeforeAll} de {@link BaseDeSocket}: esta clase necesita su propia replica. */
    @BeforeAll
    static void levantar() {
        servidor = ServidorDeSocket.levantar(Map.of(
                "aportaya.conversaciones.tiempo-real.marcos-por-segundo",
                5,
                "aportaya.conversaciones.tiempo-real.rafaga-de-marcos",
                10,
                "aportaya.conversaciones.tiempo-real.revalidar-sesion-cada",
                "PT1S",
                "aportaya.conversaciones.tiempo-real.tolerancia-caida-acceso",
                "PT1S",
                "aportaya.conversaciones.tiempo-real.cola-maxima-bytes",
                1024,
                "aportaya.conversaciones.tiempo-real.envio-maximo",
                "PT0.2S"));
    }

    @Test
    @DisplayName("Rechaza: una rafaga de marcos por encima del limite responde AP-CU152-05 y cierra con 4429")
    void rafagaCierra4429() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            c.mandarMientrasAbierto(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()), 60);
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4429);
            assertThat(c.recibidos.stream()
                            .filter(m -> "error".equals(m.path("tipo").asText()))
                            .map(m -> m.path("codigo").asText()))
                    .contains("AP-CU152-05");
        }
    }

    @Test
    @DisplayName("Rechaza: 300 marcos leido seguidos no se procesan todos — el socket se cierra con 4429")
    void rafagaDeLeidos() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandarMientrasAbierto(
                    Map.of("tipo", "leido", "conversacionId", conversacion.toString(), "hastaSecuencia", 0), 300);
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4429);
            // El cliente escribe en su buffer mas rapido de lo que llega el cierre: lo que se afirma es que el
            // servidor dejo de procesar (respondio el limite y cerro), no cuantos marcos alcanzo a escribir el cliente.
            assertThat(c.recibidos.stream()
                            .filter(m -> "error".equals(m.path("tipo").asText()))
                            .map(m -> m.path("codigo").asText()))
                    .contains("AP-CU152-05");
        }
    }

    @Test
    @DisplayName(
            "Rechaza: cerrar por uso normal — ocho envios dentro de la rafaga reciben su ack y el socket sigue abierto")
    void usoNormalNoCierra() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            for (int i = 0; i < 8; i++) {
                c.mandar(enviar(conversacion, UUID.randomUUID(), "hola " + i));
                assertThat(c.esperar("ack", ESPERA).get("repetido").asBoolean()).isFalse();
            }
            assertThat(c.cierre).isNotDone();
        }
    }

    @Test
    @DisplayName("Rechaza: tres marcos sobre conversaciones ajenas en 10 s cuentan como invalidos y cierran con 1008")
    void ajenosCuentanComoInvalidos() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            for (int i = 0; i < 3; i++) {
                c.mandar(Map.of(
                        "tipo",
                        "escribiendo",
                        "conversacionId",
                        UUID.randomUUID().toString()));
                assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
            }
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1008);
        }
    }

    @Test
    @DisplayName("Rechaza: la sesion revocada con el socket abierto cierra con 4401 en la revalidacion periodica")
    void revalidacionPeriodica() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            servidor.bean(ListaDeRevocaciones.class)
                    .registrar(new RevocacionDeSesion(
                            sesionDelCliente,
                            cliente,
                            Instant.now(),
                            Instant.now().plusSeconds(3600)));
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4401);
        }
    }

    @Test
    @DisplayName("Rechaza: una caida del puerto de acceso que persiste mas que la tolerancia cierra con 1011, no 4403")
    void caidaPersistenteCierra1011() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            servidor.bean(DoblesDeL1.Acceso.class).caido.set(true);
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1011);
        }
    }

    @Test
    @DisplayName("Rechaza: un cliente que no lee y llena la cola de envio se cierra con 1008 (no 4500) y reanuda")
    void clienteLentoCierra1008() throws Exception {
        var manejador = servidor.bean(ManejadorDelChat.class);
        var lenta = new SesionLenta();
        var hilo = Executors.newSingleThreadExecutor();
        try {
            manejador.afterConnectionEstablished(lenta);
            String autenticar =
                    JSON.writeValueAsString(Map.of("tipo", "autenticar", "boleto", boleto(cliente, sesionDelCliente)));
            hilo.submit(() -> {
                manejador.handleMessage(lenta, new TextMessage(autenticar));
                return null;
            });
            assertThat(lenta.bloqueada.await(ESPERA.toMillis(), TimeUnit.MILLISECONDS))
                    .isTrue();
            for (int i = 0; i < 9 && !lenta.cierre.isDone(); i++) {
                manejador.handleMessage(
                        lenta,
                        new TextMessage(
                                JSON.writeValueAsString(enviar(conversacion, UUID.randomUUID(), "x".repeat(200)))));
            }
            assertThat(lenta.cierre
                            .get(ESPERA.toMillis(), TimeUnit.MILLISECONDS)
                            .getCode())
                    .isEqualTo(1008);
        } finally {
            lenta.soltar();
            hilo.shutdownNow();
        }
    }
}
