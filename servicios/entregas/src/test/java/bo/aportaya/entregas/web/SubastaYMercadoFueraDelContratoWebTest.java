package bo.aportaya.entregas.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * D12 (Pablo, 2026-12-08): la subasta de cupos y el mercado de turnos salen del contrato de entregas (3.0.0). Las diez
 * rutas que respondian 410 ya no existen: 404.
 *
 * <p>Que no haya efecto lo prueba la ausencia de dobles: el controlador ya no tiene casos de uso del mercado ni de la
 * subasta a los que llamar, y los de CU-22 que levanta el corte no se tocan.
 */
@PruebaWeb(EntregasController.class)
class SubastaYMercadoFueraDelContratoWebTest {

    /**
     * «No existe» = un 4xx que no es el 410 de antes y sin su codigo. Las dos rutas bajo {@code /entregas/subastas}
     * caen en el patron de {@code /entregas/{entregaId}}: el GET lo ataja la guardia (403) y el POST es 405; las
     * demas son 404. Ninguna llega a un caso de uso: no queda ninguno.
     */
    private static final org.springframework.test.web.servlet.ResultMatcher NO_EXISTE = result -> {
        int estado = result.getResponse().getStatus();
        org.junit.jupiter.api.Assertions.assertTrue(
                estado >= 400 && estado < 500 && estado != 410, "estado inesperado para una ruta retirada: " + estado);
        org.junit.jupiter.api.Assertions.assertFalse(
                result.getResponse().getContentAsString().contains("AP-CU13"),
                "la respuesta no puede traer el codigo de la subasta ni del mercado");
    };

    private static final String ID = "c9000000-0000-4000-8000-000000000001";
    private static final String CLAVE = "c9000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    // EJEC10: las lecturas de entregas tienen su propia prueba (LecturaDeEntregasWebTest).

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEntregas consultasDeEntregas;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    static Stream<Arguments> retiradas() {
        String oferta =
                """
                {"turnoId":"%s","precio":{"monto":"5500.00","moneda":"BOB"},
                 "cargos":{"monto":"50.00","moneda":"BOB"},"vigenteHasta":"2026-12-20T12:00:00Z"}
                """
                        .formatted(ID);
        String subasta =
                """
                {"grupoId":"%s","cupoId":"%s","montoBase":{"monto":"5000.00","moneda":"BOB"},"horas":24}
                """
                        .formatted(ID, ID);
        String puja =
                """
                {"monto":{"monto":"5100.00","moneda":"BOB"},"aceptoReglamento":true}
                """;
        return Stream.of(
                Arguments.of("publicarOferta", conCuerpo(post("/entregas/mercado/ofertas"), oferta), "AP-CU130-10"),
                Arguments.of("listarOfertas", get("/entregas/mercado/ofertas"), "AP-CU130-10"),
                Arguments.of("cancelarOferta", post("/entregas/mercado/ofertas/" + ID + "/cancelacion"), "AP-CU130-10"),
                Arguments.of(
                        "comprarOferta",
                        post("/entregas/mercado/ofertas/" + ID + "/compra").header("Idempotency-Key", CLAVE),
                        "AP-CU130-10"),
                Arguments.of("abrirSubastaDeCupo", conCuerpo(post("/entregas/subastas"), subasta), "AP-CU136-09"),
                Arguments.of("listarSubastasDeCupo", get("/entregas/subastas"), "AP-CU136-09"),
                Arguments.of("consultarSubastaDeCupo", get("/entregas/subastas/" + ID), "AP-CU136-09"),
                Arguments.of(
                        "pujarEnSubasta", conCuerpo(post("/entregas/subastas/" + ID + "/pujas"), puja), "AP-CU136-09"),
                Arguments.of(
                        "cancelarSubastaDeCupo", post("/entregas/subastas/" + ID + "/cancelacion"), "AP-CU136-09"));
    }

    @ParameterizedTest(name = "{0} · la ruta ya no existe")
    @MethodSource("retiradas")
    @DisplayName("D12 · la operacion retirada del contrato 3.0.0 ya no tiene ruta: 404, no 410 ni efecto")
    void fueraDelContrato(String operacion, MockHttpServletRequestBuilder pedido, String codigo) throws Exception {
        mvc.perform(pedido.with(Sesiones.como("PARTICIPANTE"))).andExpect(NO_EXISTE);
    }

    @ParameterizedTest(name = "{0} · tampoco existe para el servicio")
    @MethodSource("retiradas")
    @DisplayName("D12 · ni la identidad de servicio de entregas encuentra la ruta: nada que pagarle a un vendedor")
    void fueraDelContratoParaElServicio(String operacion, MockHttpServletRequestBuilder pedido, String codigo)
            throws Exception {
        mvc.perform(pedido.with(Sesiones.como("SERVICIO_ENTREGAS"))).andExpect(NO_EXISTE);
    }

    @Test
    @DisplayName("D12 · el hecho para pagar al vendedor tambien desaparecio: GET /entregas/mercado/ofertas/{id} es 404")
    void ofertaParaPagoYaNoExiste() throws Exception {
        mvc.perform(get("/entregas/mercado/ofertas/" + ID).with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isNotFound());
    }
}
