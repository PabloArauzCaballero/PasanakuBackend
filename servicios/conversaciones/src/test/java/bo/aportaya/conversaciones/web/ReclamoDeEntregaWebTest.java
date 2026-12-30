package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Atender;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161Bandeja;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-162 por HTTP: contrato y entrada. La matriz sin permiso esta en {@code AtencionPermisoWebTest}. */
@PruebaWeb(ConversacionesController.class)
class ReclamoDeEntregaWebTest {

    private static final UUID T = AtencionWebTest.T;
    private static final UUID A = AtencionWebTest.A;
    private static final UUID OP = AtencionWebTest.OP;
    private static final OffsetDateTime EN = AtencionWebTest.EN;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU160Conversar conversar;

    @MockitoBean
    private AdjuntosDelTicket adjuntos;

    @MockitoBean
    private CU161Bandeja bandeja;

    @MockitoBean
    private CU161Atender atender;

    @MockitoBean
    private bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega resolver;

    @MockitoBean
    private bo.aportaya.conversaciones.aplicacion.soporte.CU162ConfirmarReclamoDeEntrega confirmar;

    @MockitoBean
    private CU153EmitirBoleto boletos;

    @Test
    @DisplayName("reclamo de entrega: resuelve con sesion, valida la entrada y traduce el reclamo; sin sesion, 401")
    void reclamoDeEntrega() throws Exception {
        String ruta = "/conversaciones/soporte/atencion/tickets/" + T + "/reclamo-de-entrega/resolucion";
        var c = AtencionWebTest.ticket(false);
        var reclamo = new bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaReclamo(
                A, OP, "Ya entregue", "150.00", "BOB", "RESUELTO", EN, EN, "CLIENTE", EN);
        var comun = new VistaTicket(
                c.id(),
                c.codigo(),
                c.categoria(),
                c.asunto(),
                c.estado(),
                null,
                1,
                0,
                EN,
                EN,
                null,
                null,
                false,
                reclamo,
                null,
                false);
        when(resolver.proponer(any(), any(), any(), any()))
                .thenReturn(new VistaEnAtencion(comun, OP, "ALTA", null, 3, EN, null, EN, EN, false, false, null));
        mvc.perform(post(ruta)
                        .with(AtencionWebTest.operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reclamoDeEntrega.monto").value("150.00"))
                .andExpect(jsonPath("$.reclamoDeEntrega.resolucion").value("CLIENTE"));
        for (String malo : List.of(
                "{\"resolucion\":\"MITAD\",\"motivo\":\"Nunca se entrego\"}",
                "{\"resolucion\":\"CLIENTE\",\"motivo\":\"corto\"}",
                "{\"resolucion\":\"CLIENTE\"}",
                "{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\",\"monto\":\"1.00\"}")) {
            mvc.perform(post(ruta)
                            .with(AtencionWebTest.operador())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\"}"))
                .andExpect(status().isUnauthorized());
        verify(resolver, org.mockito.Mockito.times(1)).proponer(eq(T), any(), eq("Nunca se entrego"), any());
    }

    @Test
    @DisplayName(
            "confirmar: exige RECLAMO_DE_ENTREGA_CONFIRMAR (un agente y REVERSO_AUTORIZAR reciben 403) y valida la entrada; sin sesion, 401")
    void confirmacion() throws Exception {
        String ruta = "/conversaciones/soporte/atencion/tickets/" + T + "/reclamo-de-entrega/confirmacion";
        String cuerpo = "{\"decision\":\"CONFIRMAR\",\"resolucion\":\"NEGOCIO\"}";
        // El agente atiende (TICKET_ATENDER) pero no confirma; autorizar reversos tampoco alcanza.
        var soloReversos = Sesiones.enSesion(Sesiones.USUARIO, A, "RIESGOS", "REVERSO_AUTORIZAR", "TICKET_ATENDER");
        mvc.perform(post(ruta)
                        .with(soloReversos)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/conversaciones/soporte/atencion/tickets/" + T + "/reclamo-de-entrega/confirmacion")
                        .with(AtencionWebTest.operador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        verify(confirmar, org.mockito.Mockito.never()).confirmar(any(), any(), any(), any());

        when(confirmar.confirmar(any(), any(), any(), any())).thenReturn(AtencionWebTest.ficha());
        var autoriza = Sesiones.enSesion(Sesiones.USUARIO, A, "JEFATURA", "RECLAMO_DE_ENTREGA_CONFIRMAR");
        for (String malo : List.of(
                "{\"decision\":\"CONFIRMAR\"}",
                "{\"decision\":\"PAGAR\",\"resolucion\":\"NEGOCIO\"}",
                "{\"decision\":\"RECHAZAR\",\"resolucion\":\"NEGOCIO\",\"motivo\":\"corto\"}")) {
            mvc.perform(post(ruta)
                            .with(autoriza)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(ruta)
                        .with(autoriza)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propuestaDeResolucion").doesNotExist());
        verify(confirmar).confirmar(eq(T), any(), any(), any());
    }

    @Test
    @DisplayName("quien solo confirma no gana ningun otro acto: tomar, responder, proponer y la bandeja, 403")
    void confirmarNoAbreNadaMas() throws Exception {
        var soloConfirma = Sesiones.enSesion(Sesiones.USUARIO, A, "RIESGOS", "RECLAMO_DE_ENTREGA_CONFIRMAR");
        String base = "/conversaciones/soporte/atencion/tickets";
        mvc.perform(get(base).with(soloConfirma)).andExpect(status().isForbidden());
        mvc.perform(post(base + "/" + T + "/toma").with(soloConfirma)).andExpect(status().isForbidden());
        mvc.perform(post(base + "/" + T + "/reclamo-de-entrega/resolucion")
                        .with(soloConfirma)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolucion\":\"CLIENTE\",\"motivo\":\"Nunca se entrego\"}"))
                .andExpect(status().isForbidden());
        verify(resolver, org.mockito.Mockito.never()).proponer(any(), any(), any(), any());
    }
}
