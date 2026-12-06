package bo.aportaya.conversaciones.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El esqueleto de la orquestadora de la Ola 3 (H3.S0.M6), operaciones REST del lote L2 (CU-153): cada una existe,
 * exige su permiso y, con sesion valida, respondia 501 sin efecto. L2 reemplazo cada fila por las pruebas de su caso
 * de uso en {@code TiempoRealWebTest} (regla 80.5.5); aca queda la matriz 401 de todas.
 */
@PruebaWeb(ConversacionesController.class)
class EsqueletoDeTiempoRealWebTest {

    private static final String C = "/conversaciones/" + UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    record Operacion(String id, HttpMethod metodo, String ruta, String cuerpo) {
        @Override
        public String toString() {
            return id;
        }
    }

    /** La matriz 401 cubre tambien las ya implementadas: su prueba de efecto vive en {@code TiempoRealWebTest}. */
    static List<Operacion> todas() {
        var todas = new java.util.ArrayList<Operacion>();
        todas.add(new Operacion(
                "emitirBoletoDeTiempoReal", HttpMethod.POST, "/conversaciones/tiempo-real/boletos", null));
        // marcarLectura dejo de ser 501 (H3.S2.M5): su efecto y su matriz negativa viven en TiempoRealWebTest.
        todas.add(new Operacion("marcarLectura", HttpMethod.POST, C + "/lectura", "{\"hastaSecuencia\":0}"));
        return todas;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("todas")
    @DisplayName("401: sin sesion ninguna operacion de tiempo real llega a la ruta")
    void sinSesionNoHayRuta(Operacion op) throws Exception {
        var pedido = request(op.metodo(), op.ruta());
        if (op.cuerpo() != null) {
            pedido.contentType(MediaType.APPLICATION_JSON).content(op.cuerpo());
        }
        mvc.perform(pedido).andExpect(status().isUnauthorized());
    }
}
