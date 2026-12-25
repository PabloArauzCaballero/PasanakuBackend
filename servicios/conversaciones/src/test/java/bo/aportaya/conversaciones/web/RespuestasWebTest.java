package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160CalificarAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas;
import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas.Borrador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaOperador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaRespuesta;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaVersion;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** La encuesta (CU-160) y las respuestas guardadas (CU-161) por HTTP: contrato y matriz negativa. */
@PruebaWeb(ConversacionesController.class)
class RespuestasWebTest {

    static final UUID T = AtencionWebTest.T;
    static final String ENCUESTA = "/conversaciones/soporte/tickets/" + T + "/encuesta";
    static final String RESPUESTAS = "/conversaciones/soporte/atencion/respuestas";
    static final String BORRADOR = "{\"titulo\":\"Pago demorado\",\"texto\":\"Tarda un dia\",\"version\":0}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU160CalificarAtencion calificar;

    @MockitoBean
    private CU161RespuestasGuardadas guardadas;

    private static RequestPostProcessor jefatura() {
        return Sesiones.como("OPERADOR", "RESPUESTA_SOPORTE_EDITAR");
    }

    private static MockHttpServletRequestBuilder poner(String ruta, String cuerpo) {
        return put(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    @DisplayName("la persona califica y recibe su ticket; repetida con otro puntaje, 409 AP-CU160-09")
    void encuesta() throws Exception {
        when(calificar.calificar(eq(T), eq(5), eq("bien"), any()))
                .thenReturn(AtencionWebTest.ticket(false))
                .thenThrow(ErroresDeSoporte.yaCalificado());
        var pedido = poner(ENCUESTA, "{\"puntaje\":5,\"comentario\":\"bien\"}")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"));
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sePuedeCalificar").value(false));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU160-09"));
    }

    @Test
    @DisplayName("fuera del contrato no llega al caso de uso: puntaje 0 o 6, sin puntaje, titulo corto, campo de mas")
    void invalidos() throws Exception {
        for (String cuerpo : List.of("{\"puntaje\":0}", "{\"puntaje\":6}", "{}")) {
            mvc.perform(poner(ENCUESTA, cuerpo).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                    .andExpect(status().is4xxClientError());
        }
        for (String cuerpo : List.of(
                "{\"titulo\":\"ab\",\"texto\":\"x\",\"version\":0}",
                "{\"titulo\":\"Pago\",\"texto\":\"x\",\"version\":0,\"activa\":false}")) {
            mvc.perform(poner(RESPUESTAS + "/" + T, cuerpo).with(jefatura())).andExpect(status().is4xxClientError());
        }
        verifyNoInteractions(calificar, guardadas);
    }

    @Test
    @DisplayName("el equipo lista, guarda y archiva sus respuestas")
    void respuestas() throws Exception {
        var vista = new VistaRespuesta(
                T,
                "Pago demorado",
                "Tarda un dia",
                "PAGOS",
                1,
                new VistaOperador(AtencionWebTest.OP, "Ana", true),
                AtencionWebTest.EN);
        when(guardadas.listar(any())).thenReturn(List.of(vista));
        when(guardadas.guardar(eq(T), eq(new Borrador("Pago demorado", "Tarda un dia", null, 0)), any()))
                .thenReturn(vista);
        mvc.perform(get(RESPUESTAS).with(AtencionWebTest.operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].categoria").value("PAGOS"))
                .andExpect(jsonPath("$.elementos[0].actualizadaPor.alias").value("Ana"));
        mvc.perform(poner(RESPUESTAS + "/" + T, BORRADOR).with(jefatura()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(delete(RESPUESTAS + "/" + T).with(jefatura())).andExpect(status().isNoContent());
        verify(guardadas).archivar(eq(T), any());
        when(guardadas.versiones(eq(T), eq(3L), eq(20), any()))
                .thenReturn(new CU161RespuestasGuardadas.PaginaDeVersiones(
                        List.of(new VistaVersion(2, "Pago", "Antes", null, true, vista.autor(), AtencionWebTest.EN)),
                        false));
        mvc.perform(get(RESPUESTAS + "/" + T + "/versiones?antesDeVersion=3").with(jefatura()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].texto").value("Antes"))
                .andExpect(jsonPath("$.elementos[0].autor.alias").value("Ana"));
    }

    @Test
    @DisplayName(
            "sin sesion 401; quien atiende usa las respuestas pero no las cambia, la persona no las ve y el operador no califica: 403")
    void permisos() throws Exception {
        var delEquipo = List.<MockHttpServletRequestBuilder>of(
                get(RESPUESTAS), poner(RESPUESTAS + "/" + T, BORRADOR), delete(RESPUESTAS + "/" + T));
        for (var pedido : delEquipo) {
            mvc.perform(pedido).andExpect(status().isUnauthorized());
        }
        mvc.perform(poner(ENCUESTA, "{\"puntaje\":5}")).andExpect(status().isUnauthorized());
        for (var quien :
                List.of(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), Sesiones.como("OPERADOR", "RECLAMO_ATENDER"))) {
            mvc.perform(get(RESPUESTAS).with(quien)).andExpect(status().isForbidden());
            mvc.perform(put("/conversaciones/soporte/atencion/respuestas/" + T)
                            .with(quien)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(BORRADOR))
                    .andExpect(status().isForbidden());
            mvc.perform(delete(RESPUESTAS + "/" + T).with(quien)).andExpect(status().isForbidden());
        }
        String versiones = "/conversaciones/soporte/atencion/respuestas/" + T + "/versiones";
        mvc.perform(get("/conversaciones/soporte/atencion/respuestas/" + T + "/versiones"))
                .andExpect(status().isUnauthorized());
        for (var pedido : List.<MockHttpServletRequestBuilder>of(
                poner(RESPUESTAS + "/" + T, BORRADOR), delete(RESPUESTAS + "/" + T), get(versiones))) {
            mvc.perform(pedido.with(AtencionWebTest.operador())).andExpect(status().isForbidden());
        }
        mvc.perform(poner(ENCUESTA, "{\"puntaje\":5}").with(AtencionWebTest.operador()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(guardadas);
        verify(calificar, org.mockito.Mockito.never()).calificar(any(), anyInt(), any(), any());
    }
}
