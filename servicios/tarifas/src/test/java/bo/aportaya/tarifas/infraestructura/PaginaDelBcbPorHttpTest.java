package bo.aportaya.tarifas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.tarifas.dominio.CotizacionOficialNoDisponible;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D29 · la descarga de la portada del BCB contra un servidor local ({@link DependidoDeEnsayo}), sin salir a la red: el
 * contrato es «200 con la pagina, o CotizacionOficialNoDisponible», en tres niveles. Correcto: 200 y la URL que se
 * descargo. Limite: el tope de tamano. Invalido: estado distinto de 200, servidor caido, respuesta que tarda mas que el
 * tiempo maximo.
 */
class PaginaDelBcbPorHttpTest {

    private static PaginaDelBcbPorHttp contra(DependidoDeEnsayo bcb, Duration tiempoMaximo) {
        return new PaginaDelBcbPorHttp(bcb.urlBase() + "/", tiempoMaximo);
    }

    @Test
    @DisplayName("Correcto · 200: devuelve la pagina y la URL de la que se descargo (parte de la procedencia)")
    void descarga() {
        try (var bcb = new DependidoDeEnsayo().responder(200, "<html>portada</html>")) {
            var descarga = contra(bcb, Duration.ofSeconds(2)).descargar();

            assertThat(descarga.html()).isEqualTo("<html>portada</html>");
            assertThat(descarga.url()).isEqualTo(bcb.urlBase() + "/");
            assertThat(bcb.peticionesRecibidas()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Límite · una pagina de justo el tope se acepta; un byte mas, no")
    void tope() {
        String justo = "x".repeat(PaginaDelBcbPorHttp.TOPE_DE_BYTES);
        try (var bcb = new DependidoDeEnsayo().responder(200, justo)) {
            assertThat(contra(bcb, Duration.ofSeconds(5)).descargar().html())
                    .hasSize(PaginaDelBcbPorHttp.TOPE_DE_BYTES);
        }
        try (var bcb = new DependidoDeEnsayo().responder(200, justo + "x")) {
            assertThatThrownBy(() -> contra(bcb, Duration.ofSeconds(5)).descargar())
                    .isInstanceOf(CotizacionOficialNoDisponible.class)
                    .hasMessageContaining("tamano");
        }
    }

    @Test
    @DisplayName("Inválido · un estado distinto de 200 (404, 500, 503) es «no disponible», no una pagina vacia")
    void estadosDeError() {
        for (int estado : new int[] {404, 500, 503}) {
            try (var bcb = new DependidoDeEnsayo().responder(estado, "<html>error</html>")) {
                assertThatThrownBy(() -> contra(bcb, Duration.ofSeconds(2)).descargar())
                        .isInstanceOf(CotizacionOficialNoDisponible.class)
                        .hasMessageContaining(String.valueOf(estado));
            }
        }
    }

    @Test
    @DisplayName("Inválido · servidor caido: no disponible, y vuelve a funcionar cuando levanta")
    void servidorCaido() {
        try (var bcb = new DependidoDeEnsayo().responder(200, "<html>portada</html>")) {
            var pagina = contra(bcb, Duration.ofSeconds(2));
            bcb.caer();
            assertThatThrownBy(pagina::descargar).isInstanceOf(CotizacionOficialNoDisponible.class);

            bcb.levantar();
            assertThat(pagina.descargar().html()).isEqualTo("<html>portada</html>");
        }
    }

    @Test
    @DisplayName("Inválido · una respuesta que tarda mas que el tiempo maximo se corta: no se espera para siempre")
    void tiempoMaximo() {
        try (var bcb =
                new DependidoDeEnsayo().responder(200, "<html>portada</html>").tardar(1500)) {
            assertThatThrownBy(() -> contra(bcb, Duration.ofMillis(300)).descargar())
                    .isInstanceOf(CotizacionOficialNoDisponible.class);
        }
    }
}
