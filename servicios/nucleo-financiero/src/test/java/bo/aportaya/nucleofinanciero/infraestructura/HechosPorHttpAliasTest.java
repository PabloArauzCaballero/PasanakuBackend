package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.ComoSeLoElige;
import bo.aportaya.nucleofinanciero.dominio.puertos.HechosDeOtrosServicios.Cuantas;
import bo.aportaya.nucleofinanciero.infraestructura.clientes.HechosPorHttp;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * tanda2-l3l5 H1.S1.M5 (F1.L3.M03, DINERO-002 y OBSERV-001) · el destino de una transferencia por alias se pide a
 * {@code grupos} por la v2 del contrato ({@code POST /grupos/participantes/resolver-alias}): el alias viaja en el
 * cuerpo y NUNCA en la URL. Tres niveles (regla 65): correcto, limite, invalido. {@code grupos} es un doble de
 * contrato (ruta, metodo y campos del OpenAPI); el proceso real de {@code grupos} NO esta cubierto aqui.
 */
class HechosPorHttpAliasTest {

    private final List<String> rutas = new CopyOnWriteArrayList<>();
    private final List<String> metodos = new CopyOnWriteArrayList<>();
    private final List<String> cuerpos = new CopyOnWriteArrayList<>();
    private volatile int estado = 200;
    private volatile String respuesta = "{}";
    private HttpServer server;
    private HechosPorHttp hechos;

    @BeforeEach
    void iniciar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            rutas.add(exchange.getRequestURI().toString());
            metodos.add(exchange.getRequestMethod());
            cuerpos.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] raw = respuesta.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(estado, raw.length);
            try (var salida = exchange.getResponseBody()) {
                salida.write(raw);
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        hechos = new HechosPorHttp(RestClient.builder(), url, url);
    }

    @AfterEach
    void cerrar() {
        server.stop(0);
    }

    @Test
    @DisplayName("correcto · el alias va por POST en el cuerpo, la URL no lo lleva, y se resuelve a la persona")
    void aliasPorCuerpo() {
        UUID persona = UUID.randomUUID();
        respuesta = "{\"existe\":true,\"usuarioId\":\"" + persona + "\"}";

        assertThat(hechos.usuarioDelAlias("ana.p")).contains(persona);

        assertThat(metodos).containsExactly("POST");
        assertThat(rutas).containsExactly("/grupos/participantes/resolver-alias");
        assertThat(rutas.get(0)).doesNotContain("ana.p");
        assertThat(cuerpos.get(0)).contains("\"alias\":\"ana.p\"");
    }

    @Test
    @DisplayName("limite · un alias con espacios, barra o acentos NO rompe la ruta: viaja intacto en el cuerpo")
    void aliasConCaracteresDeRuta() {
        respuesta = "{\"existe\":false}";

        assertThat(hechos.usuarioDelAlias("ana/p ñ?x")).isEmpty();

        assertThat(rutas).containsExactly("/grupos/participantes/resolver-alias");
        assertThat(cuerpos.get(0)).contains("ana/p ñ?x");
    }

    @Test
    @DisplayName("invalido · homonimos (422 de grupos): el destino NO se resuelve, falla cerrado")
    void homonimosNoResuelven() {
        estado = 422;
        respuesta = "{\"codigo\":\"AP-CU12-20\"}";

        assertThat(hechos.usuarioDelAlias("ana.p")).isEmpty();
    }

    @Test
    @DisplayName(
            "invalido · grupos no contesta (corte, 5xx, sin permiso, demasiados pedidos): no se sabe, y no es «no existe»")
    void gruposNoContesta() {
        respuesta = "{}";
        for (int fallo : new int[] {500, 503, 401, 403, 429}) {
            estado = fallo;
            assertThatThrownBy(() -> hechos.usuarioDelAlias("ana.p"))
                    .as("" + fallo)
                    .isInstanceOfSatisfying(
                            ServicioNoDisponible.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU12-19"));
        }
        server.stop(0);
        assertThatThrownBy(() -> hechos.usuarioDelAlias("ana.p")).isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    @DisplayName("correcto · el companero viaja en el cuerpo, por nombre o por participacion, con su nombre y su grupo")
    void companero() {
        UUID persona = UUID.randomUUID();
        respuesta = "{\"resultado\":\"UNA\",\"usuarioId\":\"" + persona
                + "\",\"nombreEnElGrupo\":\"Ana\",\"grupoNombre\":\"Los lunes\"}";

        var ana = hechos.companero(ComoSeLoElige.ALIAS, "Ana");
        assertThat(ana.usuario()).contains(persona);
        assertThat(ana.nombreEnElGrupo()).contains("Ana");
        assertThat(ana.grupo()).contains("Los lunes");
        String participacion = UUID.randomUUID().toString();
        hechos.companero(ComoSeLoElige.PARTICIPANTE, participacion);

        assertThat(rutas).containsOnly("/grupos/participantes/companero");
        assertThat(cuerpos).containsExactly("{\"alias\":\"Ana\"}", "{\"participanteId\":\"" + participacion + "\"}");
    }

    @Test
    @DisplayName(
            "limite · varias con ese nombre se distingue de ninguna; un grupos anterior, sin esa ruta, no manda a nadie")
    void variasNoEsNinguna() {
        respuesta = "{\"resultado\":\"VARIAS\"}";
        assertThat(hechos.companero(ComoSeLoElige.ALIAS, "Ana").cuantas()).isEqualTo(Cuantas.VARIAS);
        assertThat(rutas).hasSize(1);

        estado = 404;
        assertThat(hechos.companero(
                                ComoSeLoElige.PARTICIPANTE, UUID.randomUUID().toString())
                        .cuantas())
                .isEqualTo(Cuantas.NINGUNA);
        assertThat(hechos.companero(ComoSeLoElige.ALIAS, "Ana").cuantas()).isEqualTo(Cuantas.NINGUNA);
        assertThat(rutas).last().isEqualTo("/grupos/participantes/resolver-alias");
    }

    @Test
    @DisplayName("invalido · si grupos no contesta por el companero no se sabe quien es (AP-CU12-19), no es «nadie»")
    void companeroSinRespuesta() {
        respuesta = "{}";
        for (var como : ComoSeLoElige.values()) {
            String valor =
                    como == ComoSeLoElige.ALIAS ? "Ana" : UUID.randomUUID().toString();
            for (int fallo : new int[] {200, 500, 503, 401, 403, 429}) {
                estado = fallo;
                assertThatThrownBy(() -> hechos.companero(como, valor))
                        .as(como + " " + fallo)
                        .isInstanceOfSatisfying(
                                ServicioNoDisponible.class,
                                e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU12-19"));
            }
        }
        assertThat(rutas).containsOnly("/grupos/participantes/companero");
    }
}
