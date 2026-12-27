package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Descargo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Evidencia;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Pendiente;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.Vista;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * P-12 · las dos lecturas del expediente (1.6.0). Matriz de autorizacion negativa (regla 80.2.3) y contrato de la
 * respuesta: el permitido, el organizador, otro operador, el imputado, sin permisos, sin token, el inexistente y los
 * limites de la paginacion. El caso de uso va mockeado: aca se prueba la capa web; la base real, en
 * {@code CU25LecturaDeExpedienteTest}.
 */
@PruebaWeb(IncumplimientosController.class)
class LecturaDeExpedienteWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b3000000-0000-4000-8000-000000000011");
    private static final UUID DESCARGO = UUID.fromString("b3000000-0000-4000-8000-000000000012");
    private static final UUID EVIDENCIA = UUID.fromString("b3000000-0000-4000-8000-000000000013");
    private static final OffsetDateTime T = OffsetDateTime.parse("2026-12-01T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes misExpedientes;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno declarador;

    @MockitoBean
    private ApelacionDelDescargo apelacionDelDescargo;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private ConsultarExpediente lectura;

    private ResultActions detalleCon(RequestPostProcessor sesion, Object id) throws Exception {
        var peticion = get("/incumplimientos/{id}", id);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    private ResultActions listaCon(RequestPostProcessor sesion, String consulta) throws Exception {
        var peticion = get("/incumplimientos" + consulta);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    private static final UUID ANULADO = UUID.fromString("c3000000-0000-4000-8000-0000000000aa");

    private static Vista vista(String estado, Optional<Descargo> descargo, List<Evidencia> evidencias) {
        return new Vista(
                EXPEDIENTE,
                "EXP-TEST-0001",
                "APORTE_IMPAGO",
                "GRAVE",
                estado,
                Dinero.de("500.00", Moneda.BOB),
                30,
                0,
                T,
                T.plusDays(5),
                descargo,
                Optional.empty(),
                evidencias,
                Optional.of(ANULADO));
    }

    private ResultActions avisar(RequestPostProcessor sesion) throws Exception {
        var peticion = post("/incumplimientos/{id}/aviso", EXPEDIENTE);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    @Test
    @DisplayName("R-GAR-21 · avisar de nuevo: solo quien resuelve; ausente es 404 y sin aviso pendiente es 422")
    void avisarDeNuevoWeb() throws Exception {
        var riesgos = Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER");
        when(avisarDeNuevo.aPedido(eq(EXPEDIENTE), any())).thenReturn(true);
        avisar(riesgos)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pedido").value(true));

        when(avisarDeNuevo.aPedido(eq(EXPEDIENTE), any())).thenThrow(new ConsultarExpediente.ExpedienteNoEncontrado());
        avisar(riesgos).andExpect(status().isNotFound());
        reset(avisarDeNuevo);
        when(avisarDeNuevo.aPedido(eq(EXPEDIENTE), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(25, 14), "A ese expediente no le falta ningun aviso."));
        avisar(riesgos)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-14"));

        reset(avisarDeNuevo);
        avisar(Sesiones.como("PARTICIPANTE")).andExpect(status().isForbidden());
        avisar(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isForbidden());
        avisar(null).andExpect(status().isUnauthorized());
        verifyNoInteractions(avisarDeNuevo);
    }

    @Test
    @DisplayName("R-GAR-21 · los vencidos sin constancia: solo quien resuelve, paginado y sin decir de quien son")
    void vencidosSinAviso() throws Exception {
        when(lectura.sinAviso(eq(1), eq(25), any(), any()))
                .thenReturn(new ConsultarExpediente.PaginaSinAviso(
                        List.of(new ConsultarExpediente.CasoSinAviso(
                                EXPEDIENTE,
                                "EXP-TEST-0001",
                                "DESCARGO_HABILITADO",
                                T,
                                T.plusDays(5),
                                true,
                                Optional.of(T),
                                Optional.of("SIN_ACCESO"),
                                2)),
                        1));

        listaCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), "/sin-aviso")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].avisoQueFalta").value("DESCARGO_HABILITADO"))
                .andExpect(jsonPath("$.items[0].restringida").value(true))
                .andExpect(jsonPath("$.items[0].frenadoDesde").isNotEmpty())
                .andExpect(jsonPath("$.items[0].frenadoPor").value("SIN_ACCESO"))
                .andExpect(jsonPath("$.items[0].vecesFrenado").value(2))
                .andExpect(jsonPath("$.items[0].usuarioId").doesNotExist());
        listaCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), "/sin-aviso?limite=101")
                .andExpect(status().isBadRequest());
        listaCon(Sesiones.como("PARTICIPANTE"), "/sin-aviso").andExpect(status().isForbidden());
        listaCon(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"), "/sin-aviso")
                .andExpect(status().isForbidden());
        listaCon(null, "/sin-aviso").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName(
            "P-12 · cumplimiento lee el expediente: estado corriente, descargo y evidencia por referencia, sin el imputado")
    void cumplimientoLeeElExpediente() throws Exception {
        when(lectura.expediente(eq(EXPEDIENTE), any(), any()))
                .thenReturn(vista(
                        "NOTIFICADO",
                        Optional.of(new Descargo(DESCARGO, "PRESENTADO", "Ya pague", "[]", T, null, null)),
                        List.of(new Evidencia(EVIDENCIA, "LOG_SISTEMA", "Recordatorios acusados", null, null, T))));

        detalleCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), EXPEDIENTE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expedienteId").value(EXPEDIENTE.toString()))
                .andExpect(jsonPath("$.estado").value("NOTIFICADO"))
                .andExpect(jsonPath("$.montoInvolucrado.monto").value("500.00"))
                .andExpect(jsonPath("$.montoInvolucrado.moneda").value("BOB"))
                .andExpect(jsonPath("$.descargo.argumento").value("Ya pague"))
                .andExpect(jsonPath("$.descargo.estado").value("PRESENTADO"))
                .andExpect(jsonPath("$.descargo.resolucion").doesNotExist())
                .andExpect(jsonPath("$.reemplazaA").value(ANULADO.toString()))
                .andExpect(jsonPath("$.evidencias[0].tipo").value("LOG_SISTEMA"))
                .andExpect(jsonPath("$.usuarioId").doesNotExist())
                .andExpect(jsonPath("$.participanteId").doesNotExist());
    }

    @Test
    @DisplayName("P-12 · un expediente sin descargo responde descargo null (la pantalla no ofrece resolver)")
    void sinDescargoViajaNull() throws Exception {
        when(lectura.expediente(eq(EXPEDIENTE), any(), any()))
                .thenReturn(vista("NOTIFICADO", Optional.empty(), List.of()));

        detalleCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), EXPEDIENTE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descargo").value((Object) null))
                .andExpect(jsonPath("$.evidencias").isEmpty());
    }

    @Test
    @DisplayName("P-12 · la cola de pendientes viaja paginada con pagina, limite y total; sin parametros: 1 y 25")
    void listaPaginada() throws Exception {
        when(lectura.pendientes(anyInt(), anyInt(), any(), any()))
                .thenReturn(new ConsultarExpediente.Pagina(
                        List.of(new Pendiente(
                                EXPEDIENTE,
                                "EXP-TEST-0001",
                                "APORTE_IMPAGO",
                                "GRAVE",
                                Dinero.de("500.00", Moneda.BOB),
                                "PRESENTADO",
                                T)),
                        41));

        listaCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.limite").value(25))
                .andExpect(jsonPath("$.total").value(41))
                .andExpect(jsonPath("$.items[0].expedienteId").value(EXPEDIENTE.toString()))
                .andExpect(jsonPath("$.items[0].estadoDelDescargo").value("PRESENTADO"));
        verify(lectura).pendientes(eq(1), eq(25), any(), any());
    }

    @Test
    @DisplayName("rechaza P-12 · 404: el expediente que no existe (o que la RLS no deja ver) responde igual")
    void inexistente() throws Exception {
        when(lectura.expediente(eq(EXPEDIENTE), any(), any()))
                .thenThrow(new ConsultarExpediente.ExpedienteNoEncontrado());

        detalleCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), EXPEDIENTE)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-02"));
    }

    @Test
    @DisplayName(
            "rechaza P-12 · 400: limite 0, limite 101 y pagina 0 estan fuera de dominio y no llegan al caso de uso")
    void limitesDeLaPaginacion() throws Exception {
        var sesion = Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER");
        listaCon(sesion, "?limite=0").andExpect(status().isBadRequest());
        listaCon(sesion, "?limite=101").andExpect(status().isBadRequest());
        listaCon(sesion, "?pagina=0").andExpect(status().isBadRequest());
        verifyNoInteractions(lectura);
    }

    @Test
    @DisplayName("rechaza P-12 · 400: un id que no es uuid no llega al caso de uso")
    void idNoUuid() throws Exception {
        detalleCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"), "no-es-uuid")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(lectura);
    }

    @Test
    @DisplayName("rechaza P-12 · 403: organizador, operador sin el permiso, participante y sin permisos no leen nada")
    void sinElPermisoNoLee() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"),
                Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS", "RECLAMO_ATENDER", "COBRANZA_GESTIONAR"),
                Sesiones.como("PARTICIPANTE"),
                Sesiones.sinPermisos())) {
            detalleCon(sesion, EXPEDIENTE).andExpect(status().isForbidden());
            listaCon(sesion, "").andExpect(status().isForbidden());
        }
        verifyNoInteractions(lectura);
    }

    @Test
    @DisplayName("rechaza P-12 · 401: sin token no se lee ni el detalle ni la cola")
    void sinToken() throws Exception {
        detalleCon(null, EXPEDIENTE).andExpect(status().isUnauthorized());
        listaCon(null, "").andExpect(status().isUnauthorized());
        verifyNoInteractions(lectura);
    }
}
