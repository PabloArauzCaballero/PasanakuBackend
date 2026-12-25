package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas del socket {@code aportaya.chat.v1}: una replica real (Tomcat en puerto aleatorio,
 * PostgreSQL real) con L1 como DOBLE DECLARADO ({@link DoblesDeL1}) y un cliente WebSocket real. Datos SINTETICOS.
 */
abstract class BaseDeSocket extends BaseDeTiempoReal {

    static final Duration ESPERA = Duration.ofSeconds(10);
    static final String V1 = "aportaya.chat.v1";

    static ServidorDeSocket servidor;
    UUID cliente;
    UUID miembro;
    UUID socio;
    UUID conversacion;
    UUID sesionDelCliente;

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

    String boleto(UUID usuario, UUID sesion) {
        ContextoSesion ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return servidor.bean(CU153EmitirBoleto.class).emitir(ctx, sesion).boleto();
    }

    ClienteDeSocket conectado(UUID usuario, UUID sesion, List<Map<String, Object>> reanudar) throws Exception {
        var c = ClienteDeSocket.conectar(servidor.puerto(), V1);
        c.mandar(Map.of("tipo", "autenticar", "boleto", boleto(usuario, sesion), "reanudar", reanudar));
        JsonNode listo = c.esperar("listo", ESPERA);
        assertThat(listo.get("usuarioId").asText()).isEqualTo(usuario.toString());
        return c;
    }

    static Map<String, Object> enviar(UUID conversacion, UUID idCliente, String texto) {
        return Map.of(
                "tipo",
                "enviar",
                "conversacionId",
                conversacion.toString(),
                "mensaje",
                Map.of("idCliente", idCliente.toString(), "tipo", "TEXTO", "texto", texto));
    }

    static Map<String, Object> reanudar(UUID conversacion, long version) {
        return Map.of("conversacionId", conversacion.toString(), "version", version);
    }

    static bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar mensaje(int i) {
        return new bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar(
                UUID.randomUUID(), "TEXTO", "rafaga " + i, null, null, null, null);
    }
}
