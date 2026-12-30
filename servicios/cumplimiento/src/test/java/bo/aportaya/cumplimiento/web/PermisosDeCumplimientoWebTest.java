package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.AccionesDeCumplimiento;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato;
import bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes;
import bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo;
import bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft;
import bo.aportaya.cumplimiento.aplicacion.OficioConRespuesta;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * ADR-095 · estas rutas pedian el codigo de un rol y ahora cada una pide su permiso: el del costado no la abre, y el codigo
 * del rol suelto tampoco. Quien tiene cada permiso lo compara {@code RutasConvertidasContratoTest} con la siembra.
 */
@PruebaWeb({UifController.class, CumplimientoController.class, CribadosController.class})
@Import(AccionesDeCumplimientoWeb.class)
class PermisosDeCumplimientoWebTest {

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas salidas;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas controlDePersonas;

    @MockitoBean
    private bo.aportaya.cumplimiento.web.CribadosDePersonasWeb personasWeb;

    private static final UUID ID = UUID.fromString("c9000000-0000-4000-8000-000000000095");
    private static final String OFICIO =
            """
            {"autoridad":"UIF","numeroOficio":"SINT-1","plazoRespuesta":"2026-07-01T00:00:00Z","alcance":"sintetico",
             "documentoUrl":"https://oficios.example/1","hashDocumento":"%s","exigeBloqueoDeSaldo":false}"""
                    .formatted("a".repeat(64));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AccionesDeCumplimiento acciones;

    @MockitoBean
    private OperacionesUifWeb operaciones;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @MockitoBean
    private CU02ElevarDiligencia cu02;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02Segunda;

    @MockitoBean
    private CU03DeclararPep cu03;

    @MockitoBean
    private CU05AceptarContrato cu05;

    @MockitoBean
    private CU05ConsultarContratosVigentes contratosVigentes;

    @MockitoBean
    private CU54RegistrarRiesgoOperativo cu54;

    @MockitoBean
    private CU55GestionarIncidente cu55;

    @MockitoBean
    private AfectadosPorIncidenteWeb afectados;

    @MockitoBean
    private ConsultarBandejasLft bandejas;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143DecidirCoincidencia decidir;

    private static MockHttpServletRequestBuilder escribir(String ruta, String cuerpo) {
        return post(ruta)
                .header("Idempotency-Key", ID.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    /** Una peticion nueva por codigo: reusar el armado dejaria pegada la sesion anterior. */
    private void rechaza(Supplier<MockHttpServletRequestBuilder> peticion, String... codigos) throws Exception {
        for (String codigo : codigos) {
            mvc.perform(peticion.get().with(Sesiones.como(codigo))).andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("ver y resolver un cribado son dos permisos")
    void cribados() throws Exception {
        String resolucion = "{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\"}";
        rechaza(() -> get("/cribados/" + ID), "OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER");
        rechaza(() -> escribir("/cribados/" + ID + "/resolucion", resolucion), "OFICIAL_CUMPLIMIENTO", "CRIBADO_VER");
        verifyNoInteractions(cribar, consultar, decidir);
    }

    @Test
    @DisplayName("ver un requerimiento no alcanza para registrarlo ni responderlo, y gestionarlo no abre la lista")
    void requerimientos() throws Exception {
        String respuesta =
                "{\"respuestaUrl\":\"https://oficios.example/r/1\",\"hashRespuesta\":\"" + "d".repeat(64) + "\"}";
        rechaza(() -> get("/uif/requerimientos"), "OFICIAL_CUMPLIMIENTO", "REQUERIMIENTO_AUTORIDAD_GESTIONAR");
        rechaza(() -> escribir("/uif/requerimientos", OFICIO), "OFICIAL_CUMPLIMIENTO", "REQUERIMIENTO_AUTORIDAD_VER");
        rechaza(
                () -> escribir("/uif/requerimientos/" + ID + "/respuesta", respuesta),
                "OFICIAL_CUMPLIMIENTO",
                "REQUERIMIENTO_AUTORIDAD_VER");
        verifyNoInteractions(acciones, tablero);
    }

    @Test
    @DisplayName("preparar no es aprobar, y la respuesta es reservada: con el permiso de auditoria no se la ve")
    void laRespuestaEsReservada() throws Exception {
        String respuesta =
                "{\"respuestaUrl\":\"https://oficios.example/r/1\",\"hashRespuesta\":\"" + "d".repeat(64) + "\"}";
        for (String codigo :
                List.of("REQUERIMIENTO_AUTORIDAD_GESTIONAR", "REQUERIMIENTO_AUTORIDAD_VER", "AUDITORIA_LEER")) {
            mvc.perform(get("/uif/requerimientos/{id}/respuesta", ID).with(Sesiones.como(codigo)))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/uif/requerimientos/{id}/respuesta/aprobacion", ID)
                            .header("Idempotency-Key", ID.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(respuesta)
                            .with(Sesiones.como(codigo)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/uif/requerimientos/{id}/respuesta", ID)
                        .header("Idempotency-Key", ID.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(respuesta)
                        .with(Sesiones.como("REQUERIMIENTO_AUTORIDAD_APROBAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(acciones, tablero);
    }

    @Test
    @DisplayName("con el permiso se ve la respuesta preparada y se aprueba")
    void apruebaLaRespuesta() throws Exception {
        var ahora = OffsetDateTime.of(2026, 12, 25, 10, 0, 0, 0, ZoneOffset.UTC);
        when(acciones.respuestaPreparada(eq(ID), any()))
                .thenReturn(new OficioConRespuesta(
                        ID,
                        "UIF",
                        "SINT-1",
                        ahora,
                        "alcance",
                        "https://o/1",
                        "https://o/r",
                        "d".repeat(64),
                        ID,
                        ahora));
        when(acciones.aprobarRespuesta(eq(ID), eq("https://o/r"), eq("d".repeat(64)), any()))
                .thenReturn(new AccionesDeCumplimiento.Resultado<>(ID, true));
        String ruta = "/uif/requerimientos/" + ID + "/respuesta";

        mvc.perform(get(ruta).with(Sesiones.como("REQUERIMIENTO_AUTORIDAD_APROBAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuestaUrl").value("https://o/r"))
                .andExpect(jsonPath("$.laPreparoQuienConsulta").value(false));
        mvc.perform(escribir(
                                ruta + "/aprobacion",
                                "{\"respuestaUrl\":\"https://o/r\",\"hashRespuesta\":\"" + "d".repeat(64) + "\"}")
                        .with(Sesiones.como("REQUERIMIENTO_AUTORIDAD_APROBAR")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("con el permiso, registrar un requerimiento llega al caso de uso")
    void registraElRequerimiento() throws Exception {
        when(acciones.registrarRequerimiento(any(), any()))
                .thenReturn(new AccionesDeCumplimiento.Resultado<>(ID, true));

        mvc.perform(escribir("/uif/requerimientos", OFICIO).with(Sesiones.como("REQUERIMIENTO_AUTORIDAD_GESTIONAR")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("avisar a los afectados por un incidente pide su permiso, y con el la constancia queda")
    void notificarTitulares() throws Exception {
        String ruta = "/cumplimiento/seguridad/incidentes/" + ID + "/notificaciones";
        rechaza(() -> escribir(ruta, ""), "RESPONSABLE_SEGURIDAD", "RESPONSABLE_RIESGOS");
        verifyNoInteractions(afectados);
        when(afectados.cerrar(ID)).thenReturn(ResponseEntity.noContent().build());

        mvc.perform(escribir(ruta, "").with(Sesiones.como("INCIDENTE_TITULARES_NOTIFICAR")))
                .andExpect(status().isNoContent());
        verify(afectados).cerrar(ID);
    }
}
