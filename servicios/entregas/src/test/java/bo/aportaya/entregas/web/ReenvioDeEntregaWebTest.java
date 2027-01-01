package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-28 · R-DES-11 · las rutas del reenvio (7.6.0): cada acto con su permiso. [UI contra caso de uso doble] */
@PruebaWeb(DesembolsosController.class)
class ReenvioDeEntregaWebTest {

    private static final UUID ORDEN = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");
    private static final String PEDIDO = "{\"constancias\":[{\"ordenId\":\"" + ORDEN
            + "\",\"referencia\":\"CONSTANCIA-1\",\"fecha\":\"2027-01-01\"}]}";
    private static final String APROBACION =
            "{\"pedidoId\":\"eeeeeeee-0000-4000-8000-000000000002\",\"cuentaDestinoId\":\"eeeeeeee-0000-4000-8000-000000000003\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReenviarEntregaRechazada reenvio;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas firmas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden anulacion;

    @Test
    @DisplayName("sin token: 401 en las tres")
    void sinToken() throws Exception {
        mvc.perform(get("/desembolsos/{id}/reenvio", ORDEN)).andExpect(status().isUnauthorized());
        pedir(null).andExpect(status().isUnauthorized());
        aprobar(null).andExpect(status().isUnauthorized());
        verifyNoInteractions(reenvio);
    }

    @Test
    @DisplayName("sin permiso de entregas: 403 en las tres; auditoria mira pero no pide ni aprueba")
    void sinPermiso() throws Exception {
        mvc.perform(get("/desembolsos/{id}/reenvio", ORDEN).with(Sesiones.como("BACKOFFICE", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isForbidden());
        pedir("AUDITORIA_LEER").andExpect(status().isForbidden());
        aprobar("AUDITORIA_LEER").andExpect(status().isForbidden());
        verifyNoInteractions(reenvio);
    }

    @Test
    @DisplayName("quien pide no aprueba ni al reves: cada permiso solo abre su acto")
    void cadaPermisoSuActo() throws Exception {
        aprobar("ENTREGA_EJECUTAR").andExpect(status().isForbidden());
        pedir("ENTREGA_AUTORIZAR").andExpect(status().isForbidden());
        verifyNoInteractions(reenvio);
    }

    @Test
    @DisplayName("aprobar: 201 la primera vez y 200 la repetida, con la misma orden")
    void aprobarNuevaYRepetida() throws Exception {
        var nueva = new ReenviarEntregaRechazada.Aprobado(ORDEN, ORDEN, "ENVIADA_A_PROVEEDOR", true);
        var repetida = new ReenviarEntregaRechazada.Aprobado(ORDEN, ORDEN, "ENVIADA_A_PROVEEDOR", false);
        when(reenvio.aprobar(any(), any(), any(), any(), any())).thenReturn(nueva, repetida);

        aprobar("ENTREGA_AUTORIZAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ordenId").value(ORDEN.toString()));
        aprobar("ENTREGA_AUTORIZAR").andExpect(status().isOk());
    }

    @Test
    @DisplayName("un campo de mas en la constancia o una referencia con simbolos: 400 sin llegar al caso de uso")
    void entradaInvalida() throws Exception {
        for (String cuerpo : new String[] {
            PEDIDO.replace("\"fecha\"", "\"cuenta\":\"1\",\"fecha\""), PEDIDO.replace("CONSTANCIA-1", "<script>")
        }) {
            mvc.perform(post("/desembolsos/{id}/reenvio", ORDEN)
                            .with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(reenvio);
    }

    private org.springframework.test.web.servlet.ResultActions pedir(String permiso) throws Exception {
        var pedido = post("/desembolsos/{id}/reenvio", ORDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(PEDIDO);
        return mvc.perform(permiso == null ? pedido : pedido.with(Sesiones.como("BACKOFFICE", permiso)));
    }

    private org.springframework.test.web.servlet.ResultActions aprobar(String permiso) throws Exception {
        var pedido = post("/desembolsos/{id}/reenvio/aprobacion", ORDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(APROBACION);
        return mvc.perform(permiso == null ? pedido : pedido.with(Sesiones.como("BACKOFFICE", permiso)));
    }
}
