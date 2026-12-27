package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU09DecidirRecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.SalidaRecuperacionesAsistidas;
import bo.aportaya.plataforma.archivos.ContenidoAlmacenado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-09 §4b · quien puede que en la bandeja del equipo: verificar y aprobar son permisos distintos. */
@PruebaWeb(RecuperacionesAsistidasController.class)
class RecuperacionesAsistidasWebTest {

    private static final UUID ID = UUID.fromString("c0900000-0000-4000-8000-0000000000a1");
    private static final String BASE = "/recuperaciones-asistidas";
    private static final String CUERPO =
            "{\"motivo\":\"Las fotos coinciden\",\"evidenciaMfa\":\"evidencia-sintetica-larga-1\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU09DecidirRecuperacionAsistida decision;

    @Test
    @DisplayName("correcto: cada firma con su permiso; la bandeja, las fotos y el rechazo, con cualquiera de los dos")
    void cadaUnoLoSuyo() throws Exception {
        when(decision.listar(any(), eq(25), any(), any(), any(), any()))
                .thenReturn(new SalidaRecuperacionesAsistidas(List.of()));
        when(decision.foto(eq(ID), eq("SELFIE"), any(), any()))
                .thenAnswer(i -> new ContenidoAlmacenado(new ByteArrayInputStream(new byte[3]), 3, "image/jpeg"));
        for (String permiso : List.of("RECUPERACION_PERSONA_VERIFICAR", "RECUPERACION_PERSONA_APROBAR")) {
            mvc.perform(get(BASE).with(Sesiones.como("SOPORTE", permiso))).andExpect(status().isOk());
            mvc.perform(get(BASE + "/" + ID + "/fotos/SELFIE").with(Sesiones.como("SOPORTE", permiso)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
            mvc.perform(decidir("rechazo", permiso)).andExpect(status().isOk());
        }
        mvc.perform(decidir("verificacion", "RECUPERACION_PERSONA_VERIFICAR")).andExpect(status().isOk());
        mvc.perform(decidir("aprobacion", "RECUPERACION_PERSONA_APROBAR")).andExpect(status().isOk());
        mvc.perform(decidir("reapertura", "RECUPERACION_PERSONA_APROBAR")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("invalido: con el permiso de una firma no se da la otra")
    void unPermisoNoSirveParaElOtro() throws Exception {
        mvc.perform(decidir("aprobacion", "RECUPERACION_PERSONA_VERIFICAR")).andExpect(status().isForbidden());
        mvc.perform(decidir("verificacion", "RECUPERACION_PERSONA_APROBAR")).andExpect(status().isForbidden());
        mvc.perform(decidir("reapertura", "RECUPERACION_PERSONA_VERIFICAR")).andExpect(status().isForbidden());
        verify(decision, never()).aprobar(any(), any(), anyBoolean(), any(), any());
        verify(decision, never()).verificar(any(), any(), anyBoolean(), any(), any());
    }

    @Test
    @DisplayName("invalido: sin sesion 401; con otro permiso, o la persona misma, 403")
    void sinPermiso() throws Exception {
        for (String accion : List.of("verificacion", "aprobacion", "rechazo", "reapertura")) {
            mvc.perform(post(BASE + "/" + ID + "/" + accion)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO))
                    .andExpect(status().isUnauthorized());
            mvc.perform(decidir(accion, "SEGURIDAD_ACCESO_RESTABLECER")).andExpect(status().isForbidden());
        }
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(get("/recuperaciones-asistidas/{id}/fotos/{cara}", ID, "SELFIE")
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(decision);
    }

    @Test
    @DisplayName("limite: una cara que no existe o un motivo corto es 400 y no llega al caso de uso")
    void entradaInvalida() throws Exception {
        mvc.perform(get(BASE + "/" + ID + "/fotos/OTRA")
                        .with(Sesiones.como("SOPORTE", "RECUPERACION_PERSONA_VERIFICAR")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE + "/" + ID + "/rechazo")
                        .with(Sesiones.como("SOPORTE", "RECUPERACION_PERSONA_VERIFICAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"no\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(decision);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder decidir(
            String accion, String permiso) {
        return post(BASE + "/" + ID + "/" + accion)
                .with(Sesiones.como("SOPORTE", permiso))
                .contentType(MediaType.APPLICATION_JSON)
                .content(CUERPO);
    }
}
