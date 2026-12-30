package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarDevolucion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Condicion 84 · las dos firmas del permiso de una sola devolucion: solo Cumplimiento, con su sesion. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class PermisoDeDevolucionWebTest {

    private static final UUID SOLICITUD = UUID.fromString("eeeeeeee-0000-4000-8000-000000000084");
    private static final String PEDIDO = "{\"motivo\":\"Compra sintetica no entregada, se devuelve\"}";
    private static final String RUTA = "/contabilidad/reversos/{id}/permiso-de-devolucion";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private LiberarDevolucion liberar;

    private static MockHttpServletRequestBuilder pedir(String cuerpo) {
        return post(RUTA, SOLICITUD).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    @DisplayName("correcto: Cumplimiento pide (201) y aprueba (200)")
    void cumplimiento() throws Exception {
        when(liberar.pedir(eq(SOLICITUD), any(), any()))
                .thenReturn(new LiberarDevolucion.Estado(SOLICITUD, UUID.randomUUID(), "PEDIDO"));
        when(liberar.aprobar(eq(SOLICITUD), any()))
                .thenReturn(new LiberarDevolucion.Estado(SOLICITUD, UUID.randomUUID(), "APROBADO"));
        var sesion = Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS_DECIDIR");

        mvc.perform(pedir(PEDIDO).with(sesion))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PEDIDO"));
        mvc.perform(post(RUTA + "/aprobacion", SOLICITUD).with(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADO"));
    }

    @Test
    @DisplayName("invalido: otro cargo recibe 403 en las dos; sin token, 401")
    void otroCargo() throws Exception {
        for (String permiso : new String[] {"REVERSO_AUTORIZAR", "TESORERIA_OPERAR", "BILLETERA_OPERAR"}) {
            var sesion = Sesiones.como("BACKOFFICE", permiso);
            mvc.perform(pedir(PEDIDO).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(post(RUTA + "/aprobacion", SOLICITUD).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(RUTA, SOLICITUD)
                            .with(sesion))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/contabilidad/reversos/{solicitudId}/permiso-de-devolucion", SOLICITUD)
                        .with(Sesiones.como("BACKOFFICE", "REVERSO_AUTORIZAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PEDIDO))
                .andExpect(status().isForbidden());
        mvc.perform(pedir(PEDIDO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(liberar);
    }

    @Test
    @DisplayName("limite: sin motivo, con uno corto o con un campo de mas, 400 y no se llama a nadie")
    void cuerpo() throws Exception {
        var sesion = Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS_DECIDIR");
        for (String malo : new String[] {
            "{}", "{\"motivo\":\"corto\"}", "{\"motivo\":\"Compra sintetica no entregada\",\"aprobadaPor\":\"x\"}"
        }) {
            mvc.perform(pedir(malo).with(sesion)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(liberar);
    }
}
