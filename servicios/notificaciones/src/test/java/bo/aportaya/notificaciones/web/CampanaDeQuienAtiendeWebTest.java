package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta;
import bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria;
import bo.aportaya.notificaciones.aplicacion.ConsultarSupresion;
import bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos;
import bo.aportaya.notificaciones.aplicacion.SolicitarAviso;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeAvisosInternos;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaMarcarTodosLeidos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Condicion 306 · la campana se abre con el permiso de atender tickets; lo que se ve lo decide el token, nunca el pedido. */
@PruebaWeb(NotificacionesController.class)
class CampanaDeQuienAtiendeWebTest {

    private static final UUID AVISO_ID = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
    private static final String LEIDO = "/notificaciones/avisos-internos/" + AVISO_ID + "/leido";
    private static final String TODOS_LEIDOS = "/notificaciones/avisos-internos/marcar-todos-leidos";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.RevisarPlantillas revisarPlantillas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria estadoDeLaMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria altaDeProveedor;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarCanalPush gestionarCanalPush;

    @MockitoBean
    private SolicitarAviso avisos;

    @MockitoBean
    private ConsultarSupresion supresiones;

    @MockitoBean
    private CU82ProcesarRespuesta cu82;

    @MockitoBean
    private ConsultarMensajeria mensajeria;

    @MockitoBean
    private GestionarAvisosInternos gestionarAvisosInternos;

    @Test
    @DisplayName("306 · con TICKET_ATENDER se abre la campana, y el filtro recibe ese permiso del token y su persona")
    void laCampanaDeQuienAtiendeTickets() throws Exception {
        when(gestionarAvisosInternos.consultar(any(), any(), anyBoolean(), anyInt(), any()))
                .thenReturn(new PaginaDeAvisosInternos().totalNoLeidos(0).elementos(List.of()));
        when(gestionarAvisosInternos.marcarLeido(eq(AVISO_ID), any(), any())).thenReturn(Optional.empty());
        when(gestionarAvisosInternos.marcarTodosLeidos(any(), any(), any()))
                .thenReturn(new SalidaMarcarTodosLeidos().modificados(0));
        var atiende = Sesiones.como("BACKOFFICE", "TICKET_ATENDER");

        // Lo que mande el pedido no agrega destinatarios: salen solo del token.
        mvc.perform(get("/notificaciones/avisos-internos")
                        .param("rolDestinatario", "ADMIN_PLATAFORMA")
                        .with(atiende))
                .andExpect(status().isOk());
        mvc.perform(post(LEIDO).with(atiende)).andExpect(status().isNotFound());
        mvc.perform(post(TODOS_LEIDOS).with(atiende)).andExpect(status().isOk());

        Set<String> suyos = Set.of("BACKOFFICE", "TICKET_ATENDER");
        verify(gestionarAvisosInternos)
                .consultar(eq(Sesiones.USUARIO), eq(suyos), eq(false), eq(20), any());
        verify(gestionarAvisosInternos).marcarLeido(eq(AVISO_ID), eq(suyos), any());
        verify(gestionarAvisosInternos).marcarTodosLeidos(eq(Sesiones.USUARIO), eq(suyos), any());
    }

    @Test
    @DisplayName(
            "306 · rechaza: sin sesion 401; con otro permiso de soporte o con el nombre del rol y sin el permiso, 403")
    void laCampanaSinElPermiso() throws Exception {
        for (var ruta : List.of(get("/notificaciones/avisos-internos"), post(LEIDO), post(TODOS_LEIDOS))) {
            mvc.perform(ruta).andExpect(status().isUnauthorized());
        }
        for (var sesion : List.of(
                Sesiones.como("BACKOFFICE", "RECLAMO_ATENDER", "SOPORTE"),
                Sesiones.como("SOPORTE"),
                Sesiones.como("PARTICIPANTE"))) {
            mvc.perform(get("/notificaciones/avisos-internos").with(sesion)).andExpect(status().isForbidden());
            mvc.perform(post(LEIDO).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(post(TODOS_LEIDOS).with(sesion)).andExpect(status().isForbidden());
        }
        // Y ver la campana no alcanza para dejar avisos en ella.
        mvc.perform(post("/notificaciones/avisos-internos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"t\",\"mensaje\":\"m\",\"tipo\":\"ALERTA\"}")
                        .with(Sesiones.como("BACKOFFICE", "TICKET_ATENDER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(gestionarAvisosInternos);
    }
}
