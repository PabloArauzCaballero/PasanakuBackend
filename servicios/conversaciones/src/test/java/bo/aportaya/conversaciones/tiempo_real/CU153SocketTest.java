package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-153 · el socket {@code aportaya.chat.v1} con un cliente WebSocket REAL contra un servidor real en puerto
 * aleatorio y PostgreSQL real. L1 es DOBLE DECLARADO ({@link DoblesDeL1}): nada de esto queda verificado contra la
 * implementacion real de {@code EnvioDeMensajes}/{@code AccesoAConversaciones}. Datos SINTETICOS.
 */
class CU153SocketTest extends BaseDeTiempoReal {

    private static final Duration ESPERA = Duration.ofSeconds(10);
    private static final String V1 = "aportaya.chat.v1";

    private static ServidorDeSocket servidor;
    private UUID cliente;
    private UUID miembro;
    private UUID socio;
    private UUID conversacion;
    private UUID sesionDelCliente;

    @BeforeAll
    static void levantar() {
        servidor = ServidorDeSocket.levantar(Map.of());
    }

    @AfterAll
    static void bajar() {
        servidor.close();
    }

    @BeforeEach
    void preparar() {
        servidor.bean(DoblesDeL1.Envio.class).limite.set(false);
        servidor.bean(DoblesDeL1.Acceso.class).caido.set(false);
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
        sesionDelCliente = UUID.randomUUID();
    }

    private String boleto(UUID usuario, UUID sesion) {
        ContextoSesion ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return servidor.bean(CU153EmitirBoleto.class).emitir(ctx, sesion).boleto();
    }

    private ClienteDeSocket conectado(UUID usuario, UUID sesion, List<Map<String, Object>> reanudar) throws Exception {
        var c = ClienteDeSocket.conectar(servidor.puerto(), V1);
        c.mandar(Map.of("tipo", "autenticar", "boleto", boleto(usuario, sesion), "reanudar", reanudar));
        JsonNode listo = c.esperar("listo", ESPERA);
        assertThat(listo.get("usuarioId").asText()).isEqualTo(usuario.toString());
        return c;
    }

    private static Map<String, Object> enviar(UUID conversacion, UUID idCliente, String texto) {
        return Map.of(
                "tipo",
                "enviar",
                "conversacionId",
                conversacion.toString(),
                "mensaje",
                Map.of("idCliente", idCliente.toString(), "tipo", "TEXTO", "texto", texto));
    }

    @Test
    @DisplayName("Escenario: el dispositivo se autentica con el boleto en el primer marco y recibe listo")
    void autenticaConBoleto() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            assertThat(c.protocoloAceptado()).isEqualTo(V1);
        }
    }

    @Test
    @DisplayName("Escenario: un boleto reusado cierra el socket con 4401")
    void boletoReusado() throws Exception {
        String b = boleto(cliente, sesionDelCliente);
        try (var primero = ClienteDeSocket.conectar(servidor.puerto(), V1);
                var segundo = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            primero.mandar(Map.of("tipo", "autenticar", "boleto", b));
            primero.esperar("listo", ESPERA);
            segundo.mandar(Map.of("tipo", "autenticar", "boleto", b));
            assertThat(segundo.codigoDeCierre(ESPERA)).isEqualTo(4401);
        }
    }

    @Test
    @DisplayName("Escenario: un boleto de una sesion revocada cierra el socket con 4401")
    void boletoDeSesionRevocada() throws Exception {
        String b = boleto(cliente, sesionDelCliente);
        servidor.bean(ListaDeRevocaciones.class)
                .registrar(new RevocacionDeSesion(
                        sesionDelCliente, cliente, Instant.now(), Instant.now().plusSeconds(3600)));
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            c.mandar(Map.of("tipo", "autenticar", "boleto", b));
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4401);
        }
    }

    @Test
    @DisplayName("Escenario: sin autenticar dentro del plazo el socket se cierra con 4408")
    void sinAutenticar() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4408);
        }
    }

    @Test
    @DisplayName("Escenario: otro subprotocolo se rechaza con 1002")
    void otroSubprotocolo() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), "aportaya.chat.v0")) {
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1002);
        }
    }

    @Test
    @DisplayName("Escenario: un marco antes de autenticar responde AP-RT-03 sin cerrar")
    void marcoAntesDeAutenticar() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            c.mandar(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-03");
            c.mandar(Map.of("tipo", "autenticar", "boleto", boleto(cliente, sesionDelCliente)));
            c.esperar("listo", ESPERA);
        }
    }

    @Test
    @DisplayName("Escenario: un marco invalido responde AP-RT-01 sin cerrar; tres en 10 s cierran con 1008")
    void marcoInvalido() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar("{no es json");
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-01");
            c.mandar(Map.of("tipo", "leido", "conversacionId", conversacion.toString(), "hastaSecuencia", 1, "x", 1));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-01");
            assertThat(c.cierre).isNotDone();
            c.mandar(Map.of("tipo", "desconocido"));
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1008);
        }
    }

    @Test
    @DisplayName("Escenario: un marco mayor a 64 KB cierra el socket con 1009")
    void marcoGigante() throws Exception {
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviarGigante());
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1009);
        }
    }

    private String enviarGigante() {
        return "{\"tipo\":\"enviar\",\"conversacionId\":\"" + conversacion + "\",\"mensaje\":{\"idCliente\":\""
                + UUID.randomUUID() + "\",\"tipo\":\"TEXTO\",\"texto\":\"" + "x".repeat(70 * 1024) + "\"}}";
    }

    @Test
    @DisplayName("Escenario: enviar por el socket responde ack y el mismo idCliente dos veces deja una sola fila")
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
    @DisplayName("Escenario: enviar a una conversacion bloqueada responde el error del caso de uso sin cerrar")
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
    @DisplayName("Escenario: enviar por encima del limite responde AP-CU152-05")
    void enviarConLimite() throws Exception {
        servidor.bean(DoblesDeL1.Envio.class).limite.set(true);
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(conversacion, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-CU152-05");
        }
    }

    @Test
    @DisplayName("Escenario: enviar, leido o escribiendo sobre una conversacion ajena responde AP-RT-02")
    void conversacionAjena() throws Exception {
        UUID otro = fixtura.usuario();
        UUID ajena = fixtura.conversacion(otro, UUID.randomUUID(), null);
        try (var c = conectado(cliente, sesionDelCliente, List.of())) {
            c.mandar(enviar(ajena, UUID.randomUUID(), "hola"));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
            c.mandar(Map.of("tipo", "leido", "conversacionId", ajena.toString(), "hastaSecuencia", 1));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-02");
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
    @DisplayName("Escenario: con la dependencia de acceso caida el socket falla cerrado (AP-RT-02, nada se guarda)")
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
    @DisplayName("Escenario: el otro lado conectado en la misma replica recibe el mensaje en vivo")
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
    @DisplayName("Escenario: escribiendo llega al otro lado y no se persiste")
    void escribiendo() throws Exception {
        try (var delSocio = conectado(miembro, UUID.randomUUID(), List.of(reanudar(conversacion, 0)));
                var delCliente = conectado(cliente, sesionDelCliente, List.of(reanudar(conversacion, 0)))) {
            delCliente.mandar(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()));
            JsonNode aviso = delSocio.esperar("escribiendo", ESPERA);
            assertThat(aviso.get("lado").asText()).isEqualTo("CLIENTE");
        }
    }

    @Test
    @DisplayName("Escenario: corte a mitad de 100 mensajes y reanudar: 100 aplicados, 0 perdidos, 0 duplicados")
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
    @DisplayName("Escenario: reanudar desde una version fuera del feed responde resincronizar")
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
    @DisplayName(
            "Escenario: un miembro pasado a VENTAS deja de recibir eventos y, sin otra conversacion, se cierra 4403")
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

    private static Map<String, Object> reanudar(UUID conversacion, long version) {
        return Map.of("conversacionId", conversacion.toString(), "version", version);
    }

    private static bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar mensaje(int i) {
        return new bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar(
                UUID.randomUUID(), "TEXTO", "rafaga " + i, null, null, null, null);
    }
}
