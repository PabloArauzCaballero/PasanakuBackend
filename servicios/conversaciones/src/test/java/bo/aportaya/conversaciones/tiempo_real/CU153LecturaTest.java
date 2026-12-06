package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-153 · marcar lectura contra PostgreSQL real (R-CHT-04, C3): GREATEST en la escritura, ENTREGADO siempre que
 * avanza la entrega, VISTO solo si nadie apago el visto, cada uno con su evento del feed y su outbox. L1 es DOBLE
 * DECLARADO ({@link DoblesDeL1}). Datos SINTETICOS.
 */
class CU153LecturaTest extends BaseDeTiempoReal {

    private CU153MarcarLectura lectura;
    private DoblesDeL1.Envio envio;
    private UUID cliente;
    private UUID miembro;
    private UUID socio;
    private UUID conversacion;

    @BeforeEach
    void preparar() {
        var acceso = new DoblesDeL1.Acceso(dsl);
        envio = new DoblesDeL1.Envio(dsl, transaccion);
        lectura = new CU153MarcarLectura(
                datos,
                new LecturaRepositorio(),
                CU153ReanudacionTest.autorizacion(acceso, new DoblesDeL1.Miembros(dsl)));
        cliente = fixtura.usuario();
        miembro = fixtura.usuario();
        socio = UUID.randomUUID();
        fixtura.miembro(socio, miembro, "ATENCION", true);
        conversacion = fixtura.conversacion(cliente, socio, miembro);
        for (int i = 0; i < 5; i++) {
            envio.enviar(cliente, conversacion, mensaje(i));
        }
    }

    private static MensajeAEnviar mensaje(int i) {
        return new MensajeAEnviar(UUID.randomUUID(), "TEXTO", "hola " + i, null, null, null, null);
    }

    private CU153MarcarLectura.Posicion marcar(UUID quien, long hasta) {
        return enTransaccion(() -> lectura.marcar(contextoDe(quien), conversacion, hasta));
    }

    private List<String> tiposDelFeed() {
        return dslFixtura
                .fetch(
                        """
                        SELECT tipo FROM conversaciones.evento_conversacion WHERE conversacion_id = ?
                        AND tipo IN ('ENTREGADO', 'VISTO') ORDER BY version
                        """,
                        conversacion)
                .map(r -> r.get(0, String.class));
    }

    private long outboxDeLectura() {
        return contar(
                """
                SELECT count(*) FROM conversaciones.evento_dominio WHERE agregado_id = ?
                AND payload->>'tipoEvento' IN ('ENTREGADO', 'VISTO')
                """,
                conversacion);
    }

    @Test
    @DisplayName(
            "Cuadre: el socio lee hasta la secuencia 5 — posicion 5 y en el feed ENTREGADO y VISTO, cada uno con su outbox")
    void leeYEmiteEntregadoYVisto() {
        var posicion = marcar(miembro, 5);

        assertThat(posicion.ultimaSecuenciaEntregada()).isEqualTo(5);
        assertThat(posicion.ultimaSecuenciaLeida()).isEqualTo(5);
        assertThat(tiposDelFeed()).containsExactly("ENTREGADO", "VISTO");
        assertThat(outboxDeLectura()).isEqualTo(2);
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT datos->>'lado', (datos->>'hastaSecuencia')::int FROM
                                conversaciones.evento_conversacion WHERE conversacion_id = ? AND tipo = 'VISTO'
                                """,
                                conversacion)
                        .intoArray())
                .containsExactly("SOCIO", 5);
    }

    @Test
    @DisplayName("Fuera de orden: una marca menor llega despues y la posicion no retrocede ni emite eventos (R-CHT-04)")
    void nuncaRetrocede() {
        marcar(miembro, 5);
        var segunda = marcar(miembro, 3);
        var tercera = marcar(miembro, 5);

        assertThat(segunda.ultimaSecuenciaLeida()).isEqualTo(5);
        assertThat(tercera.ultimaSecuenciaLeida()).isEqualTo(5);
        assertThat(tiposDelFeed()).containsExactly("ENTREGADO", "VISTO");
        assertThat(outboxDeLectura()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Rechaza: VISTO si el cliente apago el visto en la conversacion — el socio que lee solo emite ENTREGADO")
    void vistoApagadoEnLaConversacion() {
        fixtura.apagarVisto(conversacion, cliente);
        marcar(miembro, 5);
        assertThat(tiposDelFeed()).containsExactly("ENTREGADO");
    }

    @Test
    @DisplayName("Rechaza: VISTO si quien lee apago el visto en general — solo emite ENTREGADO")
    void vistoApagadoGlobal() {
        fixtura.apagarVistoGlobal(miembro);
        marcar(miembro, 5);
        assertThat(tiposDelFeed()).containsExactly("ENTREGADO");
    }

    @Test
    @DisplayName(
            "Dado un participante que marca leído más allá de la última secuencia · Cuando envía la lectura · Entonces recibe 422 AP-CU153-03")
    void fueraDeRango() {
        assertThatThrownBy(() -> marcar(miembro, 6))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU153-03"));
        assertThat(tiposDelFeed()).isEmpty();
    }

    @Test
    @DisplayName("Rechaza: marcar lectura en una conversacion ajena no la revela (BOLA)")
    void ajena() {
        UUID otro = fixtura.usuario();
        assertThatThrownBy(() -> marcar(otro, 1)).isInstanceOf(ConversacionNoVisible.class);
        assertThat(tiposDelFeed()).isEmpty();
    }

    @Test
    @DisplayName("Concurrencia: los dos lados conectados — el marco leido avisa en vivo ENTREGADO y VISTO al otro")
    void leidoPorElSocket() throws Exception {
        try (var servidor = ServidorDeSocket.levantar(Map.of());
                var delCliente = conectado(servidor, cliente);
                var delSocio = conectado(servidor, miembro)) {
            delSocio.mandar(Map.of("tipo", "leido", "conversacionId", conversacion.toString(), "hastaSecuencia", 5));
            JsonNode entregado = esperarEvento(delCliente, "ENTREGADO");
            JsonNode visto = esperarEvento(delCliente, "VISTO");
            assertThat(entregado.get("datos").get("hastaSecuencia").asLong()).isEqualTo(5);
            assertThat(visto.get("datos").get("lado").asText()).isEqualTo("SOCIO");
        }
    }

    @Test
    @DisplayName(
            "Dado un socio que apagó el visto en una conversación · Cuando lee los mensajes del cliente · Entonces el cliente recibe ENTREGADO y no recibe VISTO")
    void leidoSinVistoPorElSocket() throws Exception {
        fixtura.apagarVisto(conversacion, miembro);
        try (var servidor = ServidorDeSocket.levantar(Map.of());
                var delCliente = conectado(servidor, cliente);
                var delSocio = conectado(servidor, miembro)) {
            delSocio.mandar(Map.of("tipo", "leido", "conversacionId", conversacion.toString(), "hastaSecuencia", 5));
            esperarEvento(delCliente, "ENTREGADO");
            assertThat(delCliente.eventosEn(Duration.ofSeconds(1))).isZero();
        }
    }

    private ClienteDeSocket conectado(ServidorDeSocket servidor, UUID usuario) throws Exception {
        ContextoSesion ctx = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        String boleto = servidor.bean(CU153EmitirBoleto.class)
                .emitir(ctx, UUID.randomUUID())
                .boleto();
        var c = ClienteDeSocket.conectar(servidor.puerto(), "aportaya.chat.v1");
        c.mandar(Map.of(
                "tipo",
                "autenticar",
                "boleto",
                boleto,
                "reanudar",
                List.of(Map.of("conversacionId", conversacion.toString(), "version", 5))));
        c.esperar("listo", Duration.ofSeconds(10));
        return c;
    }

    private static JsonNode esperarEvento(ClienteDeSocket c, String tipoEvento) throws Exception {
        long limite = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < limite) {
            JsonNode e = c.esperar("evento", Duration.ofSeconds(10));
            if (tipoEvento.equals(e.get("tipoEvento").asText())) {
                return e;
            }
        }
        throw new AssertionError("no llego " + tipoEvento);
    }
}
