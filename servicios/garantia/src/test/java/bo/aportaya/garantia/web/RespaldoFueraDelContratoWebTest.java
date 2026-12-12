package bo.aportaya.garantia.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * H2.S1.M1 / H2.S1.M4 (ADR-055 E7, garantia 3.0.0): el respaldo empresarial salio del contrato. Las seis rutas de
 * {@code /garantia/respaldo} ya no existen: con sesion y permiso responden 404 y no llaman a ningun caso de uso; la
 * deprecacion (410 AP-CU23-15) corrio desde 1.3.0.
 */
@PruebaWeb(GarantiaController.class)
class RespaldoFueraDelContratoWebTest {

    private static final String ID = "b5000000-0000-4000-8000-000000000001";
    private static final String CLAVE = "b5000000-0000-4000-8000-0000000000ff";
    private static final String DINERO = "{\"monto\":\"1000.00\",\"moneda\":\"BOB\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos cu67ConCifras;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    private static MockHttpServletRequestBuilder con(String ruta, String cuerpo) {
        var pedido = post(ruta).header("Idempotency-Key", CLAVE);
        return cuerpo == null
                ? pedido
                : pedido.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    static Stream<Arguments> retiradas() {
        return Stream.of(
                Arguments.of(
                        "reservarRespaldo",
                        con(
                                "/garantia/respaldo/reservas",
                                "{\"grupoId\":\"%s\",\"ciclo\":1,\"monto\":%s,\"responsableId\":\"%s\"}"
                                        .formatted(ID, DINERO, ID)),
                        "ADMIN_PLATAFORMA"),
                Arguments.of(
                        "ampliarRespaldo",
                        con("/garantia/respaldo/reservas/" + ID + "/ampliacion", "{\"monto\":%s}".formatted(DINERO)),
                        "ADMIN_PLATAFORMA"),
                Arguments.of(
                        "liberarRespaldo",
                        con("/garantia/respaldo/reservas/" + ID + "/liberacion", null),
                        "ADMIN_PLATAFORMA"),
                Arguments.of(
                        "cubrirConRespaldo",
                        con(
                                "/garantia/respaldo/coberturas",
                                "{\"grupoId\":\"%s\",\"periodoId\":\"%s\",\"turnoId\":\"%s\"}".formatted(ID, ID, ID)),
                        "ENTREGA_EJECUTAR"),
                Arguments.of(
                        "reversarCoberturaRespaldo",
                        con("/garantia/respaldo/coberturas/" + ID + "/reversa", null),
                        "ADMIN_PLATAFORMA"),
                Arguments.of(
                        "recuperarRespaldo",
                        con(
                                "/garantia/respaldo/recuperaciones",
                                "{\"pagoId\":\"%s\",\"obligacionId\":\"%s\",\"pago\":%s}".formatted(ID, ID, DINERO)),
                        "ADMIN_PLATAFORMA"));
    }

    @ParameterizedTest(name = "{0} · 404, la ruta ya no existe")
    @MethodSource("retiradas")
    void retirada(String operacion, MockHttpServletRequestBuilder pedido, String permiso) throws Exception {
        mvc.perform(pedido.with(Sesiones.como("ADMIN", permiso))).andExpect(status().isNotFound());
        verifyNoInteractions(cu66, cu67, reclamosEnCurso);
    }

    @ParameterizedTest(name = "{0} · sin sesion no se entera de que existio")
    @MethodSource("retiradas")
    void sinSesion(String operacion, MockHttpServletRequestBuilder pedido, String permiso) throws Exception {
        mvc.perform(pedido).andExpect(status().isUnauthorized());
    }
}
