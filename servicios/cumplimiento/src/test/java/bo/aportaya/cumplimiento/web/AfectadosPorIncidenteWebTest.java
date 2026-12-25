package bo.aportaya.cumplimiento.web;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados;
import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados.EstadoDelAviso;
import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados.ListaCargada;
import bo.aportaya.cumplimiento.aplicacion.CU55CerrarElAviso;
import bo.aportaya.cumplimiento.aplicacion.CU55EstimarAfectados;
import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.CierreDelAviso;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-55 · el contrato HTTP del aviso a los afectados y quien puede usarlo. */
@PruebaWeb(CumplimientoController.class)
@Import(AfectadosPorIncidenteWeb.class)
class AfectadosPorIncidenteWebTest {

    private static final UUID INCIDENTE = UUID.fromString("c5500000-0000-4000-8000-000000000001");
    private static final UUID LISTA = UUID.fromString("c5500000-0000-4000-8000-000000000002");
    private static final UUID PERSONA = UUID.fromString("c5500000-0000-4000-8000-000000000003");
    private static final String RUTA = "/cumplimiento/seguridad/incidentes/" + INCIDENTE;
    private static final OffsetDateTime HORA = OffsetDateTime.parse("2026-12-25T14:00:00Z");

    private static final AlcanceDelIncidente ALCANCE =
            new AlcanceDelIncidente(List.of("CONTACTO"), Optional.of(java.time.LocalDate.of(2026, 12, 20)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU55AvisarALosAfectados avisar;

    @MockitoBean
    private CU55CerrarElAviso cierre;

    @MockitoBean
    private CU55EstimarAfectados estimar;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia cu02;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02Segunda;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep cu03;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato cu05;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes contratosVigentes;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo cu54;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente cu55;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft bandejasLft;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    @MockitoBean
    private TableroDeCumplimientoWeb tableroDeCumplimiento;

    @MockitoBean
    private AccionesDeCumplimientoWeb accionesDeCumplimiento;

    @Test
    @DisplayName("nadie mas que Seguridad y el oficial de Cumplimiento: 401 sin sesion y 403 con otro rol")
    void acceso() throws Exception {
        var pedidos = List.of(
                get("/cumplimiento/seguridad/incidentes/{id}/afectados", INCIDENTE),
                post("/cumplimiento/seguridad/incidentes/{id}/afectados", INCIDENTE)
                        .content("{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[\"" + PERSONA + "\"]}"),
                post("/cumplimiento/seguridad/incidentes/{id}/afectados/{lista}/resolucion", INCIDENTE, LISTA)
                        .content("{\"decision\":\"CONFIRMAR\"}"),
                get("/cumplimiento/seguridad/incidentes/{id}/afectados/personas", INCIDENTE)
                        .param("situacion", "SIN_ENTREGAR"),
                post(
                                "/cumplimiento/seguridad/incidentes/{id}/afectados/personas/{persona}/aviso-por-otro-medio",
                                INCIDENTE,
                                PERSONA)
                        .content("{\"medio\":\"LLAMADA\",\"cuando\":\"2026-12-25T14:00:00Z\"}"),
                post("/cumplimiento/seguridad/incidentes/{id}/afectados/cierre", INCIDENTE)
                        .content("{\"motivo\":\"Una persona no tiene canal\"}"),
                post("/cumplimiento/seguridad/incidentes/{id}/afectados/cierre/{cierre}/resolucion", INCIDENTE, LISTA)
                        .content("{\"decision\":\"CONFIRMAR\"}"),
                post("/cumplimiento/seguridad/incidentes/{id}/afectados/estimacion", INCIDENTE)
                        .content("{\"cantidad\":3,\"motivo\":\"Aparecieron dos mas\"}"),
                post(
                                "/cumplimiento/seguridad/incidentes/{id}/afectados/estimacion/{estimacion}/resolucion",
                                INCIDENTE,
                                LISTA)
                        .content("{\"decision\":\"CONFIRMAR\"}"),
                post("/cumplimiento/seguridad/incidentes/{id}/notificaciones", INCIDENTE));
        for (var pedido : pedidos) {
            pedido.header("Idempotency-Key", LISTA.toString()).contentType(MediaType.APPLICATION_JSON);
            mvc.perform(pedido).andExpect(status().isUnauthorized());
            for (String rol : List.of(
                    "PARTICIPANTE", "ANALISTA_CUMPLIMIENTO", "AUDITORIA_LEER", "RESPONSABLE_RIESGOS", "SOPORTE")) {
                mvc.perform(pedido.with(Sesiones.como(rol))).andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(avisar, cierre, estimar);
    }

    @Test
    @DisplayName("el estado trae cantidades y la lista por confirmar; ningun identificador de afectado")
    void consultar() throws Exception {
        when(avisar.consultar(eq(INCIDENTE), any()))
                .thenReturn(new EstadoDelAviso(
                        INCIDENTE,
                        "INC-1",
                        ConteoDeAvisos.Situacion.CON_FALLIDOS,
                        new ConteoDeAvisos(500, 11, 8, 1, 2, 1),
                        Optional.empty(),
                        true,
                        true,
                        List.of(new EstimacionDeAfectados(
                                LISTA, 11, 500, "Aparecieron mas", "APLICADA", PERSONA, HORA)),
                        Optional.of(new CierreDelAviso(LISTA, 500, 11, 9, 2, "Sin canal", PERSONA, HORA)),
                        Optional.of(new ListaCargada(LISTA, 1, ALCANCE, PERSONA, HORA, true))));
        mvc.perform(get(RUTA + "/afectados").with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacion").value("CON_FALLIDOS"))
                .andExpect(jsonPath("$.declarados").value(500))
                .andExpect(jsonPath("$.afectados").value(11))
                .andExpect(jsonPath("$.cierre.sinAvisar").value(2))
                .andExpect(jsonPath("$.estimaciones[0].cantidad").value(500))
                .andExpect(jsonPath("$.estimaciones[0].laPuedeConfirmar").value(false))
                .andExpect(jsonPath("$.cierre.motivo").value("Sin canal"))
                .andExpect(jsonPath("$.cierre.loPuedeConfirmar").value(true))
                .andExpect(jsonPath("$.avisados").value(8))
                .andExpect(jsonPath("$.avisadosPorOtroMedio").value(1))
                .andExpect(jsonPath("$.enCamino").value(0))
                .andExpect(jsonPath("$.sinEntregar").value(2))
                .andExpect(jsonPath("$.sePuedeCerrar").value(true))
                .andExpect(jsonPath("$.notificadoEn").doesNotExist())
                .andExpect(jsonPath("$.listaPorConfirmar.datos[0]").value("CONTACTO"))
                .andExpect(jsonPath("$.listaPorConfirmar.desde").value("2026-12-20"))
                .andExpect(jsonPath("$.listaPorConfirmar.laPuedeConfirmar").value(true));
    }

    @Test
    @DisplayName("cargar responde 201; vacia, de mas de 2000, con datos o sin ser identificadores, 400")
    void cargar() throws Exception {
        when(avisar.cargar(eq(INCIDENTE), eq(List.of(PERSONA)), any(), any()))
                .thenReturn(new ListaCargada(LISTA, 1, ALCANCE, PERSONA, HORA, false));
        mvc.perform(conCuerpo("/afectados", "{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[\"" + PERSONA + "\"]}")
                        .with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.listaId").value(LISTA.toString()));

        String dosMilUno = String.join(",", Collections.nCopies(2001, "\"" + PERSONA + "\""));
        for (String malo : List.of(
                "{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[]}",
                "{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[" + dosMilUno + "]}",
                "{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[\"Ana\"]}",
                "{\"datos\":[\"CONTACTO\"],\"usuarioIds\":[\"" + PERSONA + "\"],\"nombre\":\"x\"}",
                "{\"datos\":[],\"usuarioIds\":[\"" + PERSONA + "\"]}",
                "{\"datos\":[\"70000001\"],\"usuarioIds\":[\"" + PERSONA + "\"]}")) {
            mvc.perform(conCuerpo("/afectados", malo).with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("confirmar, descartar y cerrar responden 204; una decision desconocida, 400")
    void resolver() throws Exception {
        for (String decision : List.of("CONFIRMAR", "DESCARTAR")) {
            mvc.perform(conCuerpo("/afectados/" + LISTA + "/resolucion", "{\"decision\":\"" + decision + "\"}")
                            .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                    .andExpect(status().isNoContent());
            verify(avisar).resolver(eq(INCIDENTE), eq(LISTA), eq("CONFIRMAR".equals(decision)), any());
        }
        mvc.perform(conCuerpo("/afectados/" + LISTA + "/resolucion", "{\"decision\":\"QUIZAS\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isBadRequest());
        mvc.perform(conCuerpo("/notificaciones", "").with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                .andExpect(status().isNoContent());
        verify(cierre).cerrar(eq(INCIDENTE), any());
    }

    @Test
    @DisplayName("estimar y resolver responden 204; cero, sin motivo o con campos de mas, 400")
    void estimacion() throws Exception {
        String ruta = "/afectados/estimacion";
        mvc.perform(conCuerpo(ruta, "{\"cantidad\":3,\"motivo\":\"Aparecieron dos mas\"}")
                        .with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                .andExpect(status().isNoContent());
        verify(estimar).estimar(eq(INCIDENTE), eq(3), eq("Aparecieron dos mas"), any());
        for (String malo : List.of(
                "{\"cantidad\":0,\"motivo\":\"Aparecieron dos mas\"}",
                "{\"cantidad\":3}",
                "{\"cantidad\":3,\"motivo\":\"corto\"}",
                "{\"cantidad\":3,\"motivo\":\"Aparecieron dos mas\",\"nombre\":\"x\"}")) {
            mvc.perform(conCuerpo(ruta, malo).with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(conCuerpo(ruta + "/" + LISTA + "/resolucion", "{\"decision\":\"DESCARTAR\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isNoContent());
        verify(estimar).resolver(eq(INCIDENTE), eq(LISTA), eq(false), any());
    }

    @Test
    @DisplayName("pedir y resolver el cierre responden 204; sin motivo, muy corto o muy largo, 400")
    void cierre() throws Exception {
        String motivo = "Dos personas no tienen canal";
        mvc.perform(conCuerpo("/afectados/cierre", "{\"motivo\":\"" + motivo + "\"}")
                        .with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                .andExpect(status().isNoContent());
        verify(cierre).pedir(eq(INCIDENTE), eq(motivo), any());
        for (String malo : List.of("{}", "{\"motivo\":\"corto\"}", "{\"motivo\":\"" + "a".repeat(501) + "\"}")) {
            mvc.perform(conCuerpo("/afectados/cierre", malo).with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                    .andExpect(status().isBadRequest());
        }
        for (String decision : List.of("CONFIRMAR", "DESCARTAR")) {
            mvc.perform(conCuerpo("/afectados/cierre/" + LISTA + "/resolucion", "{\"decision\":\"" + decision + "\"}")
                            .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                    .andExpect(status().isNoContent());
            verify(cierre).resolver(eq(INCIDENTE), eq(LISTA), eq("CONFIRMAR".equals(decision)), any());
        }
    }

    @Test
    @DisplayName("las personas van paginadas y con la hora de su aviso")
    void personas() throws Exception {
        when(avisar.personas(eq(INCIDENTE), eq("AVISADO"), any(), anyInt(), any(), any()))
                .thenReturn(List.of(new PersonaAfectada(
                        PERSONA, Optional.of(HORA), Optional.of(new AvisoPorOtroMedio("CARTA", HORA)))));
        mvc.perform(get(RUTA + "/afectados/personas")
                        .param("situacion", "AVISADO")
                        .param("limite", "1")
                        .with(Sesiones.como("RESPONSABLE_SEGURIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].avisadoEn").value("2026-12-25T14:00:00Z"))
                .andExpect(jsonPath("$.items[0].porOtroMedio.medio").value("CARTA"))
                .andExpect(jsonPath("$.proximoDespuesDe").value(PERSONA.toString()));
    }

    @Test
    @DisplayName("el aviso por otro medio responde 204; un medio desconocido o texto libre, 400")
    void porOtroMedio() throws Exception {
        String ruta = "/afectados/personas/" + PERSONA + "/aviso-por-otro-medio";
        mvc.perform(conCuerpo(ruta, "{\"medio\":\"EN_PERSONA\",\"cuando\":\"2026-12-25T14:00:00Z\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isNoContent());
        verify(avisar)
                .avisadoPorOtroMedio(eq(INCIDENTE), eq(PERSONA), eq(new AvisoPorOtroMedio("EN_PERSONA", HORA)), any());
        for (String malo : List.of(
                "{\"medio\":\"SENALES\",\"cuando\":\"2026-12-25T14:00:00Z\"}",
                "{\"medio\":\"LLAMADA\"}",
                "{\"medio\":\"LLAMADA\",\"cuando\":\"2026-12-25T14:00:00Z\",\"nota\":\"x\"}")) {
            mvc.perform(conCuerpo(ruta, malo).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                    .andExpect(status().isBadRequest());
        }
    }

    private static MockHttpServletRequestBuilder conCuerpo(String ruta, String cuerpo) {
        return post(RUTA + ruta)
                .header("Idempotency-Key", LISTA.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }
}
