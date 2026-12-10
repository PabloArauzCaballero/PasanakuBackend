package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.DenunciaVista;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.SugerenciaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * MKT Ola 1 · L2 · el contrato HTTP de CU-141 y CU-142 y su matriz de autorizacion NEGATIVA por operacion (regla
 * 80.2.3): sin token 401, otro rol 403, recurso ajeno 404 (lo decide el caso de uso: BOLA), sin {@code Idempotency-Key}
 * 400 y cada 409/422 con su codigo. El autor sale como texto, nunca como id. Lo que hace contra la base: CU141*Test y
 * CU142*Test. Datos SINTETICOS.
 */
@PruebaWeb(PublicidadController.class)
class ResenasYSugerenciasWebTest {

    private static final UUID ID = UUID.fromString("e0000000-0000-4000-8000-0000000000a1");
    private static final String CLAVE = "e0000000-0000-4000-8000-0000000000f1";
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 2, 9, 0, 0, 0, ZoneOffset.UTC);
    private static final String RESENA = "{\"estrellasProducto\":5,\"estrellasSocio\":4,\"texto\":\"Rico\"}";
    private static final String SUGERENCIA = "{\"tipo\":\"PRODUCTO\",\"estrellas\":5,\"texto\":\"Traigan té\"}";
    private static final String DENUNCIA = "{\"motivo\":\"OFENSIVA\"}";
    private static final String RESPUESTA = "{\"texto\":\"Gracias\"}";

    /** Las diez rutas: metodo, ruta y cuerpo (null en las lecturas). Las cuatro primeras exigen Idempotency-Key. */
    private static final List<String[]> RUTAS = List.of(
            new String[] {"POST", "/publicidad/compras/" + ID + "/resena", RESENA},
            new String[] {"POST", "/publicidad/resenas/" + ID + "/respuesta", RESPUESTA},
            new String[] {"POST", "/publicidad/resenas/" + ID + "/denuncia", DENUNCIA},
            new String[] {"POST", "/publicidad/socios/" + ID + "/sugerencias", SUGERENCIA},
            new String[] {
                "POST", "/publicidad/socios/" + ID + "/sugerencias/leidas", "{\"sugerenciaIds\":[\"" + ID + "\"]}"
            },
            new String[] {"GET", "/publicidad/catalogo/" + ID + "/resenas", null},
            new String[] {"GET", "/publicidad/socios/" + ID + "/resenas", null},
            new String[] {"GET", "/publicidad/socios/" + ID + "/sugerencias", null},
            new String[] {"GET", "/publicidad/sugerencias/mias", null},
            new String[] {"GET", "/publicidad/compras/mias", null});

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
    private ConsultarListadosDePublicidad listados;

    @MockitoBean
    private CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private CU141CalificarCompra cu141;

    @MockitoBean
    private CU142SugerirAlSocio cu142;

    private static ResenaVista resena(Optional<String> respuesta) {
        return new ResenaVista(
                ID,
                ID,
                ID,
                "Comprador verificado",
                5,
                4,
                Optional.of("Rico ***"),
                true,
                "PUBLICADA",
                respuesta,
                respuesta.map(r -> CUANDO),
                CUANDO);
    }

    private static SugerenciaVista sugerencia() {
        return new SugerenciaVista(
                ID, ID, "Comprador verificado", "PRODUCTO", 5, "Traigan té", false, "RECIBIDA", CUANDO);
    }

    private ResultActions pedir(String metodo, String ruta, String cuerpo, boolean conClave) throws Exception {
        MockHttpServletRequestBuilder r =
                MockMvcRequestBuilders.request(HttpMethod.valueOf(metodo), ruta).with(Sesiones.como("PARTICIPANTE"));
        if (cuerpo != null) {
            r.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        }
        return mvc.perform(conClave ? r.header("Idempotency-Key", CLAVE) : r);
    }

    private ResultActions post(String ruta, String cuerpo) throws Exception {
        return pedir("POST", ruta, cuerpo, true);
    }

    private void esperar(String ruta, String cuerpo, int estado, String codigo) throws Exception {
        post(ruta, cuerpo)
                .andExpect(status().is(estado))
                .andExpect(jsonPath("$.codigo").value(codigo));
    }

    private ResultActions get(String ruta) throws Exception {
        return pedir("GET", ruta, null, false);
    }

    @Test
    @DisplayName("401 sin sesión y 403 con otro rol en las diez rutas: ningún caso de uso se llama")
    void matrizDeAcceso() throws Exception {
        for (String[] r : RUTAS) {
            var sinSesion = MockMvcRequestBuilders.request(HttpMethod.valueOf(r[0]), r[1])
                    .header("Idempotency-Key", CLAVE);
            var operador = MockMvcRequestBuilders.request(HttpMethod.valueOf(r[0]), r[1])
                    .header("Idempotency-Key", CLAVE)
                    .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES"));
            if (r[2] != null) {
                sinSesion.contentType(MediaType.APPLICATION_JSON).content(r[2]);
                operador.contentType(MediaType.APPLICATION_JSON).content(r[2]);
            }
            mvc.perform(sinSesion).andExpect(status().isUnauthorized());
            mvc.perform(operador).andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu141, cu142);
    }

    @Test
    @DisplayName(
            "400: sin Idempotency-Key, con un campo no declarado o fuera de rango, ninguna escritura llega al caso de uso")
    void entradaInvalida() throws Exception {
        for (String[] r : RUTAS.subList(0, 4)) {
            pedir(r[0], r[1], r[2], false).andExpect(status().isBadRequest());
            pedir(r[0], r[1], r[2].replace("}", ",\"usuarioId\":\"" + ID + "\"}"), true)
                    .andExpect(status().isBadRequest());
        }
        post("/publicidad/compras/" + ID + "/resena", RESENA.replace("5", "6")).andExpect(status().isBadRequest());
        post("/publicidad/resenas/" + ID + "/denuncia", "{\"motivo\":\"ABURRIDA\"}")
                .andExpect(status().isBadRequest());
        post("/publicidad/socios/" + ID + "/sugerencias", SUGERENCIA.replace("Traigan té", ""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu141, cu142);
    }

    @Test
    @DisplayName("201 calificarCompra: la reseña ya filtrada, el autor como texto y sin el id de quien escribió")
    void calificar() throws Exception {
        when(cu141.calificar(eq(ID), eq(CLAVE), any(), any())).thenReturn(resena(Optional.empty()));
        post("/publicidad/compras/" + ID + "/resena", RESENA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resenaId").value(ID.toString()))
                .andExpect(jsonPath("$.autor").value("Comprador verificado"))
                .andExpect(jsonPath("$.texto").value("Rico ***"))
                .andExpect(jsonPath("$.textoFiltrado").value(true))
                .andExpect(jsonPath("$.estado").value("PUBLICADA"))
                .andExpect(jsonPath("$.escritaPor").doesNotExist())
                .andExpect(jsonPath("$.compraId").doesNotExist());
    }

    @Test
    @DisplayName("404 / 409 / 422 de calificarCompra con el código del contrato, nunca un 500")
    void calificarRechazos() throws Exception {
        String ruta = "/publicidad/compras/" + ID + "/resena";
        doThrow(new NoEncontrado()).when(cu141).calificar(any(), anyString(), any(), any());
        esperar(ruta, RESENA, 404, "AP-VAL-05");
        for (int n : new int[] {1, 2}) {
            doThrow(new Conflicto(CodigoError.de(141, n), "conflicto"))
                    .when(cu141)
                    .calificar(any(), anyString(), any(), any());
            esperar(ruta, RESENA, 409, "AP-CU141-0" + n);
        }
        for (int n : new int[] {3, 6}) {
            doThrow(new ErrorDeNegocio(CodigoError.de(141, n), "regla"))
                    .when(cu141)
                    .calificar(any(), anyString(), any(), any());
            esperar(ruta, RESENA, 422, "AP-CU141-0" + n);
        }
    }

    @Test
    @DisplayName(
            "200 responderResena; 404 a quien no representa; 409 AP-CU141-04 si ya tiene respuesta; 422 AP-CU141-03")
    void responder() throws Exception {
        String ruta = "/publicidad/resenas/" + ID + "/respuesta";
        when(cu141.responder(eq(ID), eq(CLAVE), eq("Gracias"), any())).thenReturn(resena(Optional.of("Gracias")));
        post(ruta, RESPUESTA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuestaSocio").value("Gracias"))
                .andExpect(jsonPath("$.respondidaEn").exists());
        doThrow(new NoEncontrado()).when(cu141).responder(any(), anyString(), anyString(), any());
        post(ruta, RESPUESTA).andExpect(status().isNotFound());
        doThrow(new Conflicto(CodigoError.de(141, 4), "ya"))
                .when(cu141)
                .responder(any(), anyString(), anyString(), any());
        esperar(ruta, RESPUESTA, 409, "AP-CU141-04");
        doThrow(new ErrorDeNegocio(CodigoError.de(141, 3), "vacio"))
                .when(cu141)
                .responder(any(), anyString(), anyString(), any());
        post(ruta, RESPUESTA).andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("201 denunciarResena ABIERTA; 404 si no está visible; 409 AP-CU141-05; 422 AP-CU141-07 y 08")
    void denunciar() throws Exception {
        String ruta = "/publicidad/resenas/" + ID + "/denuncia";
        when(cu141.denunciar(eq(ID), eq(CLAVE), eq("OFENSIVA"), isNull(), any()))
                .thenReturn(new DenunciaVista(ID, ID, "ABIERTA"));
        post(ruta, DENUNCIA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("ABIERTA"));
        doThrow(new NoEncontrado()).when(cu141).denunciar(any(), anyString(), anyString(), any(), any());
        post(ruta, DENUNCIA).andExpect(status().isNotFound());
        doThrow(new Conflicto(CodigoError.de(141, 5), "ya"))
                .when(cu141)
                .denunciar(any(), anyString(), anyString(), any(), any());
        esperar(ruta, DENUNCIA, 409, "AP-CU141-05");
        doThrow(new ErrorDeNegocio(CodigoError.de(141, 7), "propia"))
                .when(cu141)
                .denunciar(any(), anyString(), anyString(), any(), any());
        esperar(ruta, DENUNCIA, 422, "AP-CU141-07");
        doThrow(new ErrorDeNegocio(CodigoError.de(141, 8), "del socio"))
                .when(cu141)
                .denunciar(any(), anyString(), anyString(), any(), any());
        esperar(ruta, DENUNCIA, 422, "AP-CU141-08");
    }

    @Test
    @DisplayName("201 sugerirAlSocio; 404 socio no activo; 409 AP-CU142-01 sin compra entregada; 422 AP-CU142-02 y 03")
    void sugerir() throws Exception {
        String ruta = "/publicidad/socios/" + ID + "/sugerencias";
        when(cu142.sugerir(eq(ID), eq(CLAVE), any(), any())).thenReturn(sugerencia());
        post(ruta, SUGERENCIA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RECIBIDA"))
                .andExpect(jsonPath("$.autor").value("Comprador verificado"))
                .andExpect(jsonPath("$.sugeridaPor").doesNotExist());
        doThrow(new NoEncontrado()).when(cu142).sugerir(any(), anyString(), any(), any());
        post(ruta, SUGERENCIA).andExpect(status().isNotFound());
        doThrow(new Conflicto(CodigoError.de(142, 1), "no")).when(cu142).sugerir(any(), anyString(), any(), any());
        esperar(ruta, SUGERENCIA, 409, "AP-CU142-01");
        for (int n : new int[] {2, 3}) {
            doThrow(new ErrorDeNegocio(CodigoError.de(142, n), "regla"))
                    .when(cu142)
                    .sugerir(any(), anyString(), any(), any());
            esperar(ruta, SUGERENCIA, 422, "AP-CU142-0" + n);
        }
    }

    @Test
    @DisplayName("404 calificarCompra: la compra ajena responde como una inexistente y no crea nada")
    void compraAjenaNoSeCalifica() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).calificar(any(), anyString(), any(), any());
        post("/publicidad/compras/" + ID + "/resena", RESENA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 responderResena: quien no representa al socio de la reseña ajena recibe lo de una inexistente")
    void resenaAjenaNoSeResponde() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).responder(any(), anyString(), anyString(), any());
        post("/publicidad/resenas/" + ID + "/respuesta", RESPUESTA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 denunciarResena: la reseña ajena no visible responde como una inexistente")
    void resenaAjenaNoVisibleNoSeDenuncia() throws Exception {
        doThrow(new NoEncontrado()).when(cu141).denunciar(any(), anyString(), anyString(), any(), any());
        post("/publicidad/resenas/" + ID + "/denuncia", DENUNCIA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 sugerirAlSocio: un socio ajeno no activo responde como un socio inexistente")
    void socioAjenoNoActivoNoRecibeSugerencias() throws Exception {
        doThrow(new NoEncontrado()).when(cu142).sugerir(any(), anyString(), any(), any());
        post("/publicidad/socios/" + ID + "/sugerencias", SUGERENCIA)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("404 listar reseñas: la publicación o el socio ajeno no visible responde como inexistente")
    void resenasDeRecursoAjenoNoVisible() throws Exception {
        when(cu141.deLaPublicacion(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        when(cu141.delSocio(any(), any(), any(), any())).thenThrow(new NoEncontrado());
        get("/publicidad/catalogo/" + ID + "/resenas").andExpect(status().isNotFound());
        get("/publicidad/socios/" + ID + "/resenas").andExpect(status().isNotFound());
    }
}
