package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-153 · el socket con un cliente WebSocket REAL: boleto, autenticacion, subprotocolo y marcos (lista blanca, tamano).
 * L1 es DOBLE DECLARADO ({@link DoblesDeL1}): nada de esto queda verificado contra la implementacion real de
 * {@code EnvioDeMensajes}/{@code AccesoAConversaciones}. Datos SINTETICOS.
 */
class CU153SocketTest extends BaseDeSocket {

    @Test
    @DisplayName(
            "Dado un dispositivo conectado con un boleto válido · Cuando usa el mismo boleto para abrir otra conexión · Entonces la segunda conexión se cierra con 4401")
    void boletoReusado() throws Exception {
        String b = boleto(cliente, sesionDelCliente);
        try (var primero = ClienteDeSocket.conectar(servidor.puerto(), V1);
                var segundo = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            // El primero autentica: subprotocolo aceptado y «listo» con su usuario (antes era su propia prueba).
            primero.mandar(Map.of("tipo", "autenticar", "boleto", b));
            assertThat(primero.protocoloAceptado()).isEqualTo(V1);
            assertThat(primero.esperar("listo", ESPERA).get("usuarioId").asText())
                    .isEqualTo(cliente.toString());
            segundo.mandar(Map.of("tipo", "autenticar", "boleto", b));
            assertThat(segundo.codigoDeCierre(ESPERA)).isEqualTo(4401);
        }
    }

    @Test
    @DisplayName("Rechaza: un boleto de una sesion revocada cierra el socket con 4401")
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
    @DisplayName("Rechaza: sin autenticar dentro del plazo el socket se cierra con 4408")
    void sinAutenticar() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(4408);
        }
    }

    @Test
    @DisplayName("Rechaza: otro subprotocolo con 1002")
    void otroSubprotocolo() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), "aportaya.chat.v0")) {
            assertThat(c.codigoDeCierre(ESPERA)).isEqualTo(1002);
        }
    }

    @Test
    @DisplayName("Rechaza: un marco antes de autenticar responde AP-RT-03 sin cerrar")
    void marcoAntesDeAutenticar() throws Exception {
        try (var c = ClienteDeSocket.conectar(servidor.puerto(), V1)) {
            c.mandar(Map.of("tipo", "escribiendo", "conversacionId", conversacion.toString()));
            assertThat(c.esperar("error", ESPERA).get("codigo").asText()).isEqualTo("AP-RT-03");
            c.mandar(Map.of("tipo", "autenticar", "boleto", boleto(cliente, sesionDelCliente)));
            c.esperar("listo", ESPERA);
        }
    }

    @Test
    @DisplayName("Rechaza: un marco invalido responde AP-RT-01 sin cerrar; tres en 10 s cierran con 1008")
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
    @DisplayName("Rechaza: un marco mayor a 64 KB cierra el socket con 1009")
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
}
