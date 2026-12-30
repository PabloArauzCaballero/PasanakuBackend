package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** E13 H2.S1.M3 · contrato HTTP de la descarga del padron de participantes. */
// Las rutas de CU-134 son parte de IdentidadApi: las sirve IdentidadController (ver RutasDeParticipantes).
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExplicarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ResolverApelacion.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class,
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class,
            bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class
        })
class DescargaDelPadronWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.AvisarASuperusuarios avisosASuperusuarios;

    @MockitoBean
    private CU134ConsultarParticipante consulta;

    @MockitoBean
    private CU134GestionarMedida medidas;

    @MockitoBean
    private CU134LiberarEntrega liberacion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU134ExportarPadron padron;

    @Test
    @DisplayName("descargar el padron: 200 CSV adjunto, 403 sin el permiso y 429 con su rastro al pasar el tope")
    void descargarElPadron() throws Exception {
        String cuerpo = "{\"justificacion\":\"Ticket 1234 de cobro duplicado\",\"estado\":\"ACTIVO\"}";
        when(padron.exportar(any(), anyString(), any())).thenReturn("codigoPublico,nombreAbreviado\nAP-1,Juana P.\n");

        pedir("SOPORTE", "PARTICIPANTES_LEER", cuerpo)
                .andExpect(status().isOk())
                .andExpect(
                        header().string("Content-Disposition", "attachment; filename=\"padron-de-participantes.csv\""))
                .andExpect(content().contentType("text/csv;charset=UTF-8"));
        pedir("TESORERIA", "ENTREGA_EJECUTAR", cuerpo).andExpect(status().isForbidden());
        // El pedido se anota antes de armar el archivo, y sin permiso no se anota nada.
        var orden = org.mockito.Mockito.inOrder(padron);
        orden.verify(padron).anotarDescarga(any(), anyString(), any());
        orden.verify(padron).exportar(any(), anyString(), any());
        orden.verifyNoMoreInteractions();

        when(padron.exportar(any(), anyString(), any())).thenThrow(new LimiteDeUsoExcedido(Duration.ofMinutes(10)));
        pedir("SOPORTE", "PARTICIPANTES_LEER", cuerpo).andExpect(status().isTooManyRequests());
        verify(consulta).registrarFrenada(any(), anyString(), any());
    }

    private ResultActions pedir(String rol, String permiso, String cuerpo) throws Exception {
        return mvc.perform(post("/identidad/participantes/exportaciones")
                .with(Sesiones.como(rol, permiso))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }
}
