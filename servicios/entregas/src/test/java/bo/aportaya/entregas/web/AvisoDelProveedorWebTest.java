package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Resultado;
import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor.Salida;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F3.S2.M2 · {@code POST /desembolsos/avisos/{proveedor}}: ruta publica del aviso firmado. La firma la verifica el caso
 * de uso (probado con base real en {@code CU28AvisoFirmadoDelProveedorTest}); aca se prueba el contrato HTTP con el
 * caso de uso como doble declarado: 200 / 401 / 422 / 404, y que el cuerpo crudo llega tal cual.
 */
@PruebaWeb(DesembolsosController.class)
class AvisoDelProveedorWebTest {

    private static final String FIRMA = "a".repeat(64);
    private static final String CUERPO = "{\"eventoId\":\"e1\" , \"ordenId\":\"x\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU28RecibirAvisoDelProveedor aviso;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas estadoDeLasFirmas;

    @MockitoBean
    private CU28EmitirDesembolso cu28;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden anulacion;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio;

    @MockitoBean
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultas;

    private org.springframework.test.web.servlet.ResultActions enviar() throws Exception {
        return mvc.perform(post("/desembolsos/avisos/{p}", "proveedor-a")
                .header("X-Firma", FIRMA)
                .header("X-Timestamp", "1796904000")
                .contentType(MediaType.TEXT_PLAIN)
                .content(CUERPO));
    }

    @Test
    @DisplayName(
            "correcto · sin sesion de usuario y con aviso aplicado: 200 con el estado de la orden; el cuerpo llega crudo")
    void aplicado() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.PROCESADO, "ACREDITADA"));

        enviar().andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("PROCESADO"))
                .andExpect(jsonPath("$.estadoDeLaOrden").value("ACREDITADA"));

        verify(aviso).recibir(new CU28RecibirAvisoDelProveedor.Entrada("1796904000", CUERPO, FIRMA));
    }

    @Test
    @DisplayName("limite · el mismo aviso repetido responde igual (el caso de uso lo deja con un solo efecto)")
    void repetido() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.PROCESADO, "ACREDITADA"));

        enviar().andExpect(status().isOk());
        enviar().andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoDeLaOrden").value("ACREDITADA"));
    }

    @Test
    @DisplayName("invalido · firma o ventana invalida: 401 sin cuerpo, sin distinguir el motivo")
    void firmaInvalida() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.FIRMA_INVALIDA, null));

        enviar().andExpect(status().isUnauthorized())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(""));
    }

    @Test
    @DisplayName("invalido · cuerpo ilegible u orden inexistente con firma valida: 422")
    void ilegibleOInexistente() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.ILEGIBLE, null));
        enviar().andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.resultado").value("ILEGIBLE"));

        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.ORDEN_INEXISTENTE, null));
        enviar().andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.resultado").value("ORDEN_INEXISTENTE"));
    }

    @Test
    @DisplayName("invalido · sin las cabeceras de firma: 400, el caso de uso ni se consulta")
    void sinCabeceras() throws Exception {
        mvc.perform(post("/desembolsos/avisos/{p}", "proveedor-a")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(aviso);
    }

    @Test
    @DisplayName("proveedor deshabilitado (D30) · el controlador sin el caso de uso responde 404")
    void deshabilitado() {
        var c = new DesembolsosController(
                mock(bo.aportaya.entregas.aplicacion.CU28AnularOrden.class),
                mock(bo.aportaya.entregas.aplicacion.ConsultarDesembolsos.class),
                mock(bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion.class),
                mock(bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas.class),
                mock(bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada.class));

        var r = c.recibirAvisoDelProveedorDeDesembolso("proveedor-a", FIRMA, "1796904000", CUERPO);

        org.assertj.core.api.Assertions.assertThat(r.getStatusCode().value()).isEqualTo(404);
    }
}
