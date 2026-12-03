package bo.aportaya.plataforma.web.traza;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.web.errores.ControladorDeEnsayo;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * R5-12 (REV-5) · un {@code X-Request-Id} de cliente que no es UUID no puede tumbar la peticion.
 *
 * <p>Media docena de casos de uso guardan la traza con {@code UUID.fromString(ctx.traza().id())}. Con un id libre del
 * cliente ({@code abc}, texto largo, caracteres raros) eso era un 500 AP-INT-01 y, ademas, el id del cliente se
 * devolvia como traza. La ruta de ensayo hace exactamente esa conversion.
 */
@PruebaWeb(ControladorDeEnsayo.class)
class TrazaWebTest {

    @Autowired
    private MockMvc mvc;

    private MvcResult pedir(String xRequestId) throws Exception {
        return mvc.perform(get("/ensayo/traza-como-uuid").header(Traza.CABECERA, xRequestId))
                .andExpect(status().isOk())
                .andReturn();
    }

    @ParameterizedTest(name = "«{0}»")
    @ValueSource(
            strings = {
                "abc",
                "no-es-un-uuid-pero-tiene-guiones",
                "1-1-1-1-1",
                "d0000000-0000-4000-8000-00000000000g",
                "d0000000-0000-4000-8000-0000000000011",
                "<script>alert(1)</script>",
                "0123456789abcdef0123456789abcdeZ"
            })
    @DisplayName(
            "R5-12: Dado un X-Request-Id que no es UUID · Cuando llega · Entonces la respuesta es 2xx con una traza NUEVA y el id del cliente no se propaga")
    void unIdQueNoEsUuidSeReemplaza(String id) throws Exception {
        MvcResult r = pedir(id);

        String devuelta = r.getResponse().getHeader(Traza.CABECERA);
        assertThat(devuelta).isNotEqualTo(id);
        assertThat(UUID.fromString(devuelta).toString()).isEqualTo(devuelta);
        assertThat(r.getResponse().getContentAsString()).contains(devuelta).doesNotContain(id);
    }

    @ParameterizedTest(name = "«{0}»")
    @ValueSource(strings = {"85cba161-e67e-4462-86dd-b7546dae3215", "85CBA161-E67E-4462-86DD-B7546DAE3215"})
    @DisplayName(
            "R5-12: un UUID valido del cliente SI se propaga (en minusculas), para seguir la traza de punta a punta")
    void unUuidValidoSePropaga(String id) throws Exception {
        assertThat(pedir(id).getResponse().getHeader(Traza.CABECERA)).isEqualTo(id.toLowerCase());
    }

    @org.junit.jupiter.api.Test
    @DisplayName("R5-12: los 32 hex de NGINX ($request_id) se normalizan a UUID canonico")
    void elIdDeNginxSeNormaliza() throws Exception {
        assertThat(pedir("85cba161e67e446286ddb7546dae3215").getResponse().getHeader(Traza.CABECERA))
                .isEqualTo("85cba161-e67e-4462-86dd-b7546dae3215");
    }
}
