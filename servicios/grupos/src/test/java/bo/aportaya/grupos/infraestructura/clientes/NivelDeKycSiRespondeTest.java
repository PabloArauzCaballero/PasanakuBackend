package bo.aportaya.grupos.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * D26 · el traspaso distingue «identidad no contesto» de «la persona no tiene KYC». El doble de identidad es
 * {@link DependidoDeEnsayo}, en los tres niveles del contrato de {@code GET /usuarios/{id}/kyc}: correcto (200 con
 * nivel), limite (404: persona sin KYC; cuerpo vacio) e invalido (caida, 5xx, circuito abierto). {@code nivelDeKyc}, que
 * usan el alta de grupo y la postulacion, sigue degradando a NINGUNO ({@code HechosCaidaTest}).
 */
class NivelDeKycSiRespondeTest {

    private static final UUID USUARIO = UUID.fromString("d2600000-0000-4000-8000-000000000001");
    private static final int VENTANA = 10;

    private static HechosPorHttp contra(String url) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new HechosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                url,
                url,
                url,
                url,
                url,
                url,
                new ConfiguracionDeCircuito(VENTANA, 50, Duration.ofMillis(400), 3),
                bo.aportaya.plataforma.web.clientes.CredencialDeServicio.ninguna(),
                60);
    }

    @Test
    @DisplayName("Correcto · identidad contesta 200: el nivel que dice identidad, dentro de Optional")
    void contesta() {
        try (var identidad = new DependidoDeEnsayo().responder(200, "{\"nivel\":\"INTERMEDIO\"}")) {
            assertThat(contra(identidad.urlBase()).nivelDeKycSiResponde(USUARIO))
                    .contains("INTERMEDIO");
        }
    }

    @Test
    @DisplayName("Límite · 404 (persona sin KYC) y cuerpo sin nivel son NINGUNO: contestaron, no es una caida")
    void sinKycNoEsCaida() {
        try (var identidad = new DependidoDeEnsayo().responder(404, "{}")) {
            assertThat(contra(identidad.urlBase()).nivelDeKycSiResponde(USUARIO))
                    .contains("NINGUNO");
        }
        try (var identidad = new DependidoDeEnsayo().responder(200, "{}")) {
            assertThat(contra(identidad.urlBase()).nivelDeKycSiResponde(USUARIO))
                    .contains("NINGUNO");
        }
    }

    @Test
    @DisplayName("Inválido · identidad caida (nivelDeKyc sigue dando NINGUNO), con 5xx o con cuerpo ilegible: vacio")
    void caidaYCincoXX() {
        try (var identidad = new DependidoDeEnsayo().responder(200, "{\"nivel\":\"COMPLETO\"}")) {
            var hechos = contra(identidad.urlBase());
            identidad.caer();
            assertThat(hechos.nivelDeKycSiResponde(USUARIO)).isEmpty();
            assertThat(hechos.nivelDeKyc(USUARIO)).isEqualTo("NINGUNO");
        }
        try (var identidad = new DependidoDeEnsayo().responder(500, "{}")) {
            var hechos = contra(identidad.urlBase());
            assertThat(hechos.nivelDeKycSiResponde(USUARIO)).isEmpty();
        }
    }

    @Test
    @DisplayName("Inválido · un cuerpo que no es JSON tampoco es una respuesta: vacio, no una excepcion")
    void cuerpoIlegible() {
        try (var identidad = new DependidoDeEnsayo().responder(200, "<html>proxy</html>")) {
            assertThat(contra(identidad.urlBase()).nivelDeKycSiResponde(USUARIO))
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("Inválido · con el circuito abierto sigue siendo caida y no sale ninguna peticion a la red")
    void circuitoAbierto() {
        try (var identidad = new DependidoDeEnsayo().responder(200, "{\"nivel\":\"COMPLETO\"}")) {
            var hechos = contra(identidad.urlBase());
            identidad.caer();
            for (int i = 0; i < VENTANA; i++) {
                hechos.nivelDeKycSiResponde(USUARIO);
            }
            identidad.levantar();

            assertThat(hechos.nivelDeKycSiResponde(USUARIO)).isEmpty();
            assertThat(identidad.peticionesRecibidas()).isZero();
        }
    }
}
