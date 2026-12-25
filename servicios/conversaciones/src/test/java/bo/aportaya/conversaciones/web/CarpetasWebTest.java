package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU155Carpetas;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-155 por HTTP: bandeja y carpetas con la matriz negativa (401, 403, 404 para VENTAS y para el cliente, 409, 422,
 * 400). El caso de uso es un doble; la base la prueba CU155CarpetasTest.
 */
@PruebaWeb(ConversacionesController.class)
class CarpetasWebTest {

    static final UUID SOCIO = UUID.fromString("c1550000-0000-4000-8000-0000000000a1");
    static final UUID CARPETA = UUID.fromString("c1550000-0000-4000-8000-0000000000b1");
    static final String S = "/conversaciones/socios/" + SOCIO;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU155Carpetas cu155;

    @Test
    @DisplayName("bandeja: 200 con la pagina; 404 a VENTAS o al cliente; 400 con un filtro de carpeta invalido")
    void bandeja() throws Exception {
        when(cu155.bandeja(eq(SOCIO), isNull(), anyBoolean(), anyInt(), isNull(), any()))
                .thenReturn(new Vistas.PaginaDeConversaciones(List.of(ConversacionesWebTest.vista(false)), null))
                .thenThrow(ErroresDelChat.noEncontrado());
        when(cu155.bandeja(eq(SOCIO), eq("no-es-uuid"), anyBoolean(), anyInt(), isNull(), any()))
                .thenThrow(new ErroresDelChat.ConsultaInvalida("filtro"));
        var pedido = get(S + "/bandeja").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"));
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.elementos[0].conversacionId").value(ConversacionesWebTest.CONVERSACION.toString()));
        mvc.perform(pedido).andExpect(status().isNotFound());
        mvc.perform(get(S + "/bandeja?carpeta=no-es-uuid").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
    }

    @Test
    @DisplayName("carpetas: 200 la lista, 201 al crear, 409 AP-CU155-01 duplicada, 422 AP-CU155-02 al limite")
    void crear() throws Exception {
        when(cu155.carpetas(eq(SOCIO), any())).thenReturn(List.of(new Vistas.VistaCarpeta(CARPETA, "Pedidos", 0, 2)));
        when(cu155.crear(eq(SOCIO), eq("Pedidos"), eq(0), any()))
                .thenReturn(new Vistas.VistaCarpeta(CARPETA, "Pedidos", 0, 0))
                .thenThrow(ErroresDelChat.carpetaDuplicada())
                .thenThrow(ErroresDelChat.limiteDeCarpetas());
        mvc.perform(get(S + "/carpetas").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].noLeidas").value(2));
        var pedido = post(S + "/carpetas")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Pedidos\",\"orden\":0}");
        mvc.perform(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.carpetaId").value(CARPETA.toString()));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU155-01"));
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU155-02"));
    }

    @Test
    @DisplayName(
            "rechaza el nombre en blanco: 400 AP-VAL-01 con el campo nombre señalado, sin eco de lo escrito (R0 H-6)")
    void nombreEnBlanco() throws Exception {
        when(cu155.crear(eq(SOCIO), eq("   "), eq(0), any()))
                .thenThrow(new ErroresDelChat.EntradaInvalida("nombre", "El nombre no puede quedar en blanco."));
        mvc.perform(post(S + "/carpetas")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"   \",\"orden\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle.nombre").value("El nombre no puede quedar en blanco."));
    }

    @Test
    @DisplayName("editar, borrar y mover: 200, 204, 409 AP-CU155-03 y 400 por esquema")
    void editarBorrarMover() throws Exception {
        when(cu155.editar(eq(SOCIO), eq(CARPETA), eq("Reclamos"), isNull(), any()))
                .thenReturn(new Vistas.VistaCarpeta(CARPETA, "Reclamos", 0, 0))
                .thenThrow(ErroresDelChat.carpetaNoDisponible());
        var editar = patch(S + "/carpetas/" + CARPETA)
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Reclamos\"}");
        mvc.perform(editar)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Reclamos"));
        mvc.perform(editar)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU155-03"));
        mvc.perform(delete(S + "/carpetas/" + CARPETA).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNoContent());
        UUID conversacion = UUID.randomUUID();
        doThrow(ErroresDelChat.carpetaNoDisponible()).when(cu155).mover(eq(conversacion), eq(CARPETA), any());
        mvc.perform(put("/conversaciones/" + conversacion + "/carpeta")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"carpetaId\":\"" + CARPETA + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU155-03"));
        mvc.perform(put("/conversaciones/" + UUID.randomUUID() + "/carpeta")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNoContent());
        mvc.perform(post(S + "/carpetas")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"" + "x".repeat(41) + "\",\"orden\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401 sin token y 403 con otro rol en bandeja y carpetas; no llegan al caso de uso")
    void matrizNegativa() throws Exception {
        mvc.perform(get(S + "/bandeja")).andExpect(status().isUnauthorized());
        mvc.perform(get(S + "/carpetas").with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(delete(S + "/carpetas/" + CARPETA).with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu155);
    }
}
