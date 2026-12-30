package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria;
import bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria;
import bo.aportaya.notificaciones.aplicacion.PlantillaNoEncontrada;
import bo.aportaya.notificaciones.aplicacion.RevisarPlantillas;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EstadoDeCanales;
import bo.aportaya.notificaciones.dominio.PlataformaDeMensajeria;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * L11 · Plantillas with four-eyes review, channel state and provider registration over HTTP: the negative authorization
 * matrix (no token 401, insufficient permission 403 without reaching the use case), the contract's 400s (extra field,
 * a secret VALUE where the secret NAME goes) and the 404/409 codes. Synthetic data.
 */
@PruebaWeb(NotificacionesController.class)
class PlantillasConAprobacionWebTest {

    private static final UUID VERSION = UUID.fromString("c1100000-0000-4000-8000-000000000001");
    private static final String VERSION_NUEVA = "{\"idioma\":\"es-BO\",\"cuerpo\":\"Hola {{nombre}}\","
            + "\"variables\":[{\"nombre\":\"nombre\",\"tipo\":\"string\"}]}";
    private static final String PLANTILLA_NUEVA =
            "{\"codigo\":\"PL_PRUEBA\",\"evento\":\"aviso.prueba\",\"canal\":\"CORREO\","
                    + "\"descripcion\":\"Sintetica\",\"categoriaProveedor\":\"UTILITY\",\"version\":" + VERSION_NUEVA
                    + "}";
    private static final String PROVEEDOR = "{\"codigo\":\"PRV_PRUEBA\",\"nombre\":\"Sintetico\",\"canales\":[\"SMS\"],"
            + "\"urlBase\":\"https://proveedor.invalid\",\"referenciaCredenciales\":\"%s\","
            + "\"limiteMensajesPorSegundo\":10,\"prioridad\":5}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RevisarPlantillas revision;

    @MockitoBean
    private ConsultarEstadoDeLaMensajeria estado;

    @MockitoBean
    private DarDeAltaProveedorDeMensajeria alta;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarCanalPush gestionarCanalPush;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.SolicitarAviso avisos;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarSupresion supresiones;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta cu82;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria consultarMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos gestionarAvisosInternos;

    private static RequestPostProcessor admin() {
        return Sesiones.como(
                "ADMIN_PLATAFORMA",
                "PLANTILLA_MENSAJE_PROPONER",
                "PLANTILLA_MENSAJE_DECIDIR",
                "PROVEEDOR_MENSAJERIA_PROPONER",
                "PROVEEDOR_MENSAJERIA_DECIDIR",
                "AUDITORIA_LEER"); // lo que la siembra le da al cargo
    }

    private static MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder p, String cuerpo) {
        return p.contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .content(cuerpo);
    }

    private static RevisionDePlantilla.Detalle detalle(String estadoRevision) {
        return new RevisionDePlantilla.Detalle(
                UUID.randomUUID(),
                "PL_PRUEBA",
                "CORREO",
                VERSION,
                2,
                "es-BO",
                null,
                "Hola {{nombre}}",
                "{\"nombre\": \"string\"}",
                estadoRevision,
                UUID.randomUUID(),
                null,
                null);
    }

    @Test
    @DisplayName("correcto: proponer responde 201 PENDIENTE; aprobar 200 con el texto y sus variables")
    void correcto() throws Exception {
        when(revision.proponerPlantilla(any(), any(), any()))
                .thenReturn(new RevisionDePlantilla.Propuesta(UUID.randomUUID(), VERSION, 1, "PENDIENTE"));
        when(revision.aprobar(eq(VERSION), any())).thenReturn(detalle("APROBADA"));

        mvc.perform(conCuerpo(post("/notificaciones/plantillas"), PLANTILLA_NUEVA)
                        .with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoRevision").value("PENDIENTE"));
        mvc.perform(post("/notificaciones/plantillas/versiones/" + VERSION + "/aprobacion")
                        .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoRevision").value("APROBADA"))
                .andExpect(jsonPath("$.variables[0].nombre").value("nombre"))
                .andExpect(jsonPath("$.propuestaPorMi").value(false));
    }

    @Test
    @DisplayName("rechaza: sin token 401 en las siete operaciones nuevas, y nadie llega al caso de uso")
    void sinToken() throws Exception {
        mvc.perform(conCuerpo(post("/notificaciones/plantillas"), PLANTILLA_NUEVA))
                .andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(post("/notificaciones/plantillas/" + UUID.randomUUID() + "/versiones"), VERSION_NUEVA))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/notificaciones/plantillas/versiones/" + VERSION)).andExpect(status().isUnauthorized());
        mvc.perform(post("/notificaciones/plantillas/versiones/" + VERSION + "/aprobacion"))
                .andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(
                        post("/notificaciones/plantillas/versiones/" + VERSION + "/rechazo"), "{\"motivo\":\"no\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/notificaciones/estado")).andExpect(status().isUnauthorized());
        mvc.perform(conCuerpo(post("/notificaciones/proveedores"), PROVEEDOR.formatted("SECRETO_X")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(revision, estado, alta);
    }

    @Test
    @DisplayName("rechaza: AUDITORIA_LEER lee pero no escribe; un participante no ve el estado (403)")
    void rolInsuficiente() throws Exception {
        var auditor = Sesiones.como("AUDITOR", "AUDITORIA_LEER");
        mvc.perform(conCuerpo(post("/notificaciones/plantillas"), PLANTILLA_NUEVA)
                        .with(auditor))
                .andExpect(status().isForbidden());
        mvc.perform(post("/notificaciones/plantillas/versiones/" + VERSION + "/aprobacion")
                        .with(auditor))
                .andExpect(status().isForbidden());
        mvc.perform(conCuerpo(post("/notificaciones/proveedores"), PROVEEDOR.formatted("SECRETO_X"))
                        .with(auditor))
                .andExpect(status().isForbidden());
        mvc.perform(get("/notificaciones/estado").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(revision, estado, alta);
    }

    @Test
    @DisplayName("rechaza: un campo de mas (400) y un VALOR de secreto donde va su nombre (400)")
    void fueraDeContrato() throws Exception {
        mvc.perform(conCuerpo(
                                post("/notificaciones/plantillas"),
                                PLANTILLA_NUEVA.replace("{\"codigo\"", "{\"activa\":true,\"codigo\""))
                        .with(admin()))
                .andExpect(status().isBadRequest());
        mvc.perform(conCuerpo(post("/notificaciones/proveedores"), PROVEEDOR.formatted("sk_live_abc123"))
                        .with(admin()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(revision, alta);
    }

    @Test
    @DisplayName("limite: auto-aprobacion 409 AP-CU80-10 y version inexistente 404 AP-CU80-13")
    void codigosDeError() throws Exception {
        when(revision.aprobar(eq(VERSION), any()))
                .thenThrow(new ConflictoDeEstado(CodigoError.de(80, 10), "Quien propuso no puede revisarla."));
        when(revision.ver(any(), any())).thenThrow(new PlantillaNoEncontrada());

        mvc.perform(post("/notificaciones/plantillas/versiones/" + VERSION + "/aprobacion")
                        .with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU80-10"));
        mvc.perform(get("/notificaciones/plantillas/versiones/" + UUID.randomUUID())
                        .with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU80-13"));
    }

    @Test
    @DisplayName("correcto: el estado sale por canal y el alta responde 201 inactiva")
    void estadoYAlta() throws Exception {
        when(estado.consultar(any()))
                .thenReturn(new ConsultarEstadoDeLaMensajeria.Estado(
                        false,
                        List.of(new EstadoDeCanales.DeCanal(Canal.CORREO, EstadoDeCanales.Estado.SIMULADO, 0, 1))));
        when(alta.darDeAlta(any(), any()))
                .thenReturn(new PlataformaDeMensajeria.Proveedor(
                        UUID.randomUUID(), "PRV_PRUEBA", "Sintetico", "SMS", false, 5, new BigDecimal("100.00")));

        mvc.perform(get("/notificaciones/estado").with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.despachoHabilitado").value(false))
                .andExpect(jsonPath("$.canales[0].estado").value("SIMULADO"));
        mvc.perform(conCuerpo(post("/notificaciones/proveedores"), PROVEEDOR.formatted("SECRETO_X"))
                        .with(admin()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activo").value(false));
    }
}
