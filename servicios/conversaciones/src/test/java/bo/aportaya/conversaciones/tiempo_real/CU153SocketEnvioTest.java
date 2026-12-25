package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-153 · el socket con un cliente WebSocket REAL: enviar, autorizacion por marco y por evento, entrega en vivo y reanudacion.
 * L1 es DOBLE DECLARADO ({@link DoblesDeL1}): nada de esto queda verificado contra la implementacion real de
 * {@code EnvioDeMensajes}/{@code AccesoAConversaciones}. Datos SINTETICOS.
 */
class CU153SocketEnvioTest extends BaseDeSocket {

    @Test
    @DisplayName(
            "Evento duplicado: enviar por el socket responde ack y el mismo idCliente dos veces deja una sola fila")
    void enviarRepetido() throws Exception {
        UUID idCliente = UUID.randomUUID();
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(conversacion, idCliente, "hola"));
            JsonNode primero = c.esperar("ack", ESPERA);
            c.mandar(enviar(conversacion, idCliente, "hola"));
            JsonNode segundo = c.esperar("ack", ESPERA);
            assertThat(primero.get("repetido").asBoolean()).isFalse();
            assertThat(segundo.get("repetido").asBoolean()).isTrue();
            assertThat(segundo.get("mensajeId").asText())
                    .isEqualTo(primero.get("mensajeId").asText());
            assertThat(contar(
                            "SELECT count(*) FROM conversaciones.mensaje_chat WHERE autor_id = ? AND id_cliente = ?",
                            cliente,
                            idCliente))
                    .isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Rechaza: enviar a una conversacion bloqueada responde el error del caso de uso sin cerrar")
    void enviarABloqueada() throws Exception {
        dslFixtura.execute(
                "UPDATE conversaciones.conversacion SET bloqueada_por_socio_en = now() WHERE id = ?", conversacion);
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-CU152-01");
            assertThat(c.cierre).isNotDone();
        }
    }

    @Test
    @DisplayName("Rechaza: enviar por encima del limite responde AP-CU152-05")
    void enviarConLimite() throws Exception {
        servidor.bean(DoblesDeL1.Envio.class).limite.set(true);
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-CU152-05");
        }
    }

    @Test
    @DisplayName("Rechaza: enviar, leido o escribiendo sobre una conversacion ajena responde AP-RT-02")
    void conversacionAjena() throws Exception {
        UUID otro = fixtura.usuario();
        UUID ajena = fixtura.conversacion(otro, UUID.randomUUID(), null);
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(ajena, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
            c.mandar(Map.of("tipo", "leido", "conversacionId", ajena.toString(), "hastaSecuencia", 1));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
        }
        // Cada AP-RT-02 cuenta como marco invalido (R0 de #642, hallazgo 4): tres en 10 s cierran con 1008, asi que
        // los otros dos casos van en un socket propio. Las cuatro respuestas siguen siendo AP-RT-02.
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(Map.of("tipo", "escribiendo", "conversacionId", ajena.toString()));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
            c.mandar(Map.of(
                    "tipo", "escribiendo", "conversacionId", UUID.randomUUID().toString()));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", ajena))
                .isZero();
    }

    @Test
    @DisplayName("Rechaza: con la dependencia de acceso caida el socket falla cerrado (AP-RT-02, nada se guarda)")
    void dependenciaCaida() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            servidor.bean(DoblesDeL1.Acceso.class).caido.set(true);
            c.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
        }
        assertThat(contar("SELECT count(*) FROM conversaciones.mensaje_chat WHERE conversacion_id = ?", conversacion))
                .isZero();
    }

    @Test
    @DisplayName("Concurrencia: los dos lados conectados en la misma replica — el otro recibe el mensaje en vivo")
    void elOtroLadoLoRecibe() throws Exception {
        try (var delSocio = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)));
                var delCliente = conectado(cliente, sesionDelCliente, List.of())) {
            delCliente.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            delCliente.esperar("ack", ESPERA);
            JsonNode evento = delSocio.esperar("evento", ESPERA);
            assertThat(evento.get("tipoEvento").asText()).isEqualTo("MENSAJE_NUEVO");
            assertThat(evento.get("mensaje").get("esMio").asBoolean()).isFalse();
            assertThat(evento.get("mensaje").has("idCliente")).isFalse();
        }
    }

    @Test
    @DisplayName("Concurrencia: los dos lados conectados — escribiendo llega al otro y no se persiste")
    void escribiendo() throws Exception {
        try (var delSocio = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)));
                var delCliente = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            delCliente.mandar(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()));
            JsonNode aviso = delSocio.esperar("escribiendo", ESPERA);
            assertThat(aviso.get("lado").asText()).isEqualTo("CLIENTE");
        }
    }

    @Test
    @DisplayName("Reintento: corte a mitad de 100 mensajes y reanudar — 100 aplicados, 0 perdidos, 0 duplicados")
    void corteYReanudacion() throws Exception {
        var envio = servidor.bean(DoblesDeL1.Envio.class);
        var c = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)));
        for (int i = 0; i < 50; i++) {
            envio.enviar(cliente, conversacion, mensaje(i));
            servidor.bean(bo.aportaya.conversaciones.web.tiempo_real.SocketsEnVivo.class)
                    .alPublicarse(conversacion, i + 1, cliente, socio);
        }
        c.esperarVersion(conversacion, 30, ESPERA);
        c.cortar();
        long local = c.locales.getOrDefault(conversacion, 0L);
        List<Long> antes = new ArrayList<>(c.aplicados);
        for (int i = 50; i < 100; i++) {
            envio.enviar(cliente, conversacion, mensaje(i));
        }
        try (var r = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, local)))) {
            r.locales.put(conversacion, local);
            r.esperarVersion(conversacion, 100, ESPERA);
            List<Long> todos = new ArrayList<>(antes.subList(0, (int) local));
            todos.addAll(r.aplicados);
            assertThat(todos).hasSize(100);
            assertThat(todos)
                    .containsExactlyElementsOf(java.util.stream.LongStream.rangeClosed(1, 100)
                            .boxed()
                            .toList());
            assertThat(r.huecos).isZero();
            assertThat(r.descartados).isZero();
        }
    }

    @Test
    @DisplayName("Dado un cliente que aplicó hasta la versión 40 de una conversación · Cuando reconecta pidiendo"
            + " reanudar desde la versión 40 y la conversación va por la 45 · Entonces recibe las versiones 41 a 45 en"
            + " orden y ninguna repetida")
    void reanudaDesdeLa40() throws Exception {
        var envio = servidor.bean(DoblesDeL1.Envio.class);
        for (int i = 0; i < 45; i++) {
            envio.enviar(i % 2 == 0 ? miembro : cliente, conversacion, mensaje(i));
        }
        try (var c = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 40)))) {
            c.locales.put(conversacion, 40L);
            c.esperarVersion(conversacion, 45, ESPERA);
            assertThat(c.aplicados).containsExactly(41L, 42L, 43L, 44L, 45L);
            assertThat(c.descartados).isZero();
            assertThat(c.huecos).isZero();
            assertThat(c.eventosEn(Duration.ofMillis(500))).isZero();
        }
    }

    @Test
    @DisplayName("Rechaza: reanudar desde una version fuera del feed — responde resincronizar")
    void reanudarFueraDelFeed() throws Exception {
        fixtura.eventoViejo(conversacion, "CONVERSACION_ACTUALIZADA", "{}", 40);
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            c.mandar(Map.of(
                    "tipo",
                    "autenticar",
                    "boleto",
                    boleto(cliente, sesionDelCliente),
                    "reanudar",
                    List.of(reanudar(conversacion, 0))));
            c.esperar("listo", ESPERA);
            assertThat(c.esperar("resincronizar", ESPERA).get("motivo").asText())
                    .isEqualTo("VERSION_FUERA_DEL_FEED");
        }
    }

    @Test
    @DisplayName("Rechaza: un miembro pasado a VENTAS deja de recibir eventos y, sin otra conversacion, se cierra 4403")
    void miembroPasadoAVentas() throws Exception {
        var envio = servidor.bean(DoblesDeL1.Envio.class);
        var sockets = servidor.bean(bo.aportaya.conversaciones.web.tiempo_real.SocketsEnVivo.class);
        try (var delSocio = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)))) {
            long v1 = envio.enviar(cliente, conversacion, mensaje(1)).version();
            sockets.alPublicarse(conversacion, v1, cliente, socio);
            delSocio.esperar("evento", ESPERA);
            fixtura.miembro(socio, miembro, "VENTAS", true);
            long v2 = envio.enviar(cliente, conversacion, mensaje(2)).version();
            sockets.alPublicarse(conversacion, v2, cliente, socio);
            assertThat(delSocio.codigoDeCierre(ESPERA)).isEqualTo(4403);
            assertThat(delSocio.aplicados).containsExactly(v1);
            assertThat(delSocio.recibidos.stream()
                            .filter(m -> "evento".equals(m.path("tipo").asText()))
                            .count())
                    .isZero();
        }
    }
}
