package bo.aportaya.entregas.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F3.S2.M2 · con el proveedor de desembolso APAGADO (el valor por omision: {@code aportaya.proveedor-desembolso.habilitado}
 * no esta en true, no hay receptor de avisos) el endpoint responde {@code 401}, el mismo motivo generico de una firma
 * invalida: no revela que el servicio no tenga proveedor, y nadie acredita nada.
 */
@PruebaWeb(DesembolsosController.class)
class AvisoDeDesembolsoSinProveedorWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas estadoDeLasFirmas;

    @MockitoBean
    private CU28EmitirDesembolso cu28;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden anulacion;

    @MockitoBean
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultas;

    @Test
    @DisplayName("sin proveedor de desembolso habilitado el aviso responde 401 generico")
    void sinProveedor() throws Exception {
        mvc.perform(post("/desembolsos/avisos/PROVEEDOR_X")
                        .contentType(MediaType.TEXT_PLAIN)
                        .header("X-Firma", "a".repeat(64))
                        .header("X-Timestamp", "1796904000")
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
