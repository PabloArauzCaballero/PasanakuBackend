package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * R2-1 de #630: {@code marcarSugerenciasLeidas} cumple el {@code 400} del contrato 1.4.0 para los ids repetidos
 * ({@code uniqueItems: true}; decision de Pablo 2026-12-06 sobre AMB-L2-12). Tres niveles del contrato: correcto (ids
 * distintos → 200), limite (un id, cincuenta ids → 200) e invalido (repetido, el mismo UUID con otra caja, lista vacia,
 * cincuenta y uno → 400 {@code AP-VAL-02} sin llamar al caso de uso). Lo que hace contra la base: CU142Test. Datos
 * SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class SugerenciasLeidasWebTest {

    private static final UUID SOCIO = UUID.fromString("d0000000-0000-4000-8000-0000000000b1");
    private static final UUID UNA = UUID.fromString("d0000000-0000-4000-8000-0000000000aa");
    private static final UUID OTRA = UUID.fromString("d0000000-0000-4000-8000-0000000000bb");
    private static final String RUTA = "/publicidad/socios/" + SOCIO + "/sugerencias/leidas";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU110AltaDeAnunciante cu110;

    @MockitoBean
    private CU111CrearCampana cu111;

    @MockitoBean
    private CU112ModerarPieza cu112;

    @MockitoBean
    private CU113EntregarAnuncio cu113;

    @MockitoBean
    private CU114LiquidarPublicidad cu114;

    @MockitoBean
    bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes pendientes;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private ConsultarMisCompras misCompras;

    @MockitoBean
    private CU141CalificarCompra cu141;

    @MockitoBean
    private CU142SugerirAlSocio cu142;

    @Test
    @DisplayName("correcto: dos ids distintos llegan al caso de uso en el orden enviado y responde 200 con marcadas")
    void idsDistintos() throws Exception {
        when(cu142.marcarLeidas(eq(SOCIO), eq(List.of(UNA, OTRA)), any())).thenReturn(2);
        marcar(comillas(List.of(UNA.toString(), OTRA.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marcadas").value(2));
        verify(cu142).marcarLeidas(eq(SOCIO), eq(List.of(UNA, OTRA)), any());
    }

    @Test
    @DisplayName("limite: un solo id y cincuenta ids distintos se aceptan con 200")
    void unoYCincuenta() throws Exception {
        when(cu142.marcarLeidas(eq(SOCIO), anyList(), any())).thenReturn(0);
        marcar(comillas(List.of(UNA.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.marcadas").value(0));
        marcar(comillas(distintos(50))).andExpect(status().isOk());
    }

    @Test
    @DisplayName("invalido: el mismo id dos veces es 400 AP-VAL-02 y no se marca nada")
    void idRepetido() throws Exception {
        marcar(comillas(List.of(UNA.toString(), OTRA.toString(), UNA.toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu142);
    }

    @Test
    @DisplayName("invalido: el mismo UUID en mayusculas y en minusculas es el mismo id, 400 AP-VAL-02")
    void repetidoConOtraCaja() throws Exception {
        marcar(comillas(List.of(UNA.toString(), UNA.toString().toUpperCase())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu142);
    }

    @Test
    @DisplayName("invalido: cincuenta ids con un repetido (el borde de tamano no tapa el repetido) es 400 AP-VAL-02")
    void cincuentaConUnRepetido() throws Exception {
        var ids = distintos(49);
        ids.add(ids.get(0));
        marcar(comillas(ids))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(cu142);
    }

    @Test
    @DisplayName("invalido: lista vacia y cincuenta y uno ids son 400 sin llamar al caso de uso")
    void fueraDeTamano() throws Exception {
        marcar("[]").andExpect(status().isBadRequest());
        marcar(comillas(distintos(51))).andExpect(status().isBadRequest());
        verifyNoInteractions(cu142);
    }

    private ResultActions marcar(String lista) throws Exception {
        return mvc.perform(post(RUTA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sugerenciaIds\":" + lista + "}")
                .with(Sesiones.como("PARTICIPANTE")));
    }

    private static String comillas(List<String> ids) {
        return ids.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    private static List<String> distintos(int cuantos) {
        var ids = new ArrayList<String>();
        for (int i = 0; i < cuantos; i++) {
            ids.add(String.format("d0000000-0000-4000-8000-%012d", i + 1));
        }
        return ids;
    }
}
