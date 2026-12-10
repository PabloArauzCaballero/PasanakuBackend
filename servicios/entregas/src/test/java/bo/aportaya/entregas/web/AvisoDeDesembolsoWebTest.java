package bo.aportaya.entregas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F3.S2.M2 · {@code POST /desembolsos/avisos/{proveedorCodigo}}: el contrato HTTP del aviso firmado del proveedor (el caso
 * de uso y su firma ya se prueban contra PostgreSQL en {@code CU28AvisoFirmadoDelProveedorTest}; aca va doblado, declarado).
 *
 * <p>Tres niveles: correcto (la ruta es publica, llega el cuerpo CRUDO byte a byte con sus dos cabeceras y la orden queda
 * ACREDITADA), limite (orden inexistente o cuerpo ilegible responden 200 DESCARTADO, no 4xx, para que el proveedor no
 * reintente un aviso que no se puede aplicar), invalido (firma invalida 401 sin cuerpo; faltan cabeceras 400).
 */
@PruebaWeb(DesembolsosController.class)
class AvisoDeDesembolsoWebTest {

    private static final String RUTA = "/desembolsos/avisos/PROVEEDOR_X";
    private static final String FIRMA = "a".repeat(64);
    private static final String CUERPO =
            "{ \"eventoId\" : \"ev-1\",\n \"ordenId\":\"b1000000-0000-4000-8000-000000000001\" }";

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
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultas;

    private org.springframework.test.web.servlet.ResultActions enviar(String cuerpo) throws Exception {
        return mvc.perform(post(RUTA)
                .contentType(MediaType.TEXT_PLAIN)
                .header("X-Firma", FIRMA)
                .header("X-Timestamp", "1796904000")
                .content(cuerpo));
    }

    @Test
    @DisplayName(
            "correcto: sin sesion (ruta publica), el cuerpo llega CRUDO con su firma y timestamp; la orden queda ACREDITADA")
    void procesado() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.PROCESADO, "ACREDITADA"));

        enviar(CUERPO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PROCESADO"))
                .andExpect(jsonPath("$.estadoDeLaOrden").value("ACREDITADA"));

        var entrada = ArgumentCaptor.forClass(CU28RecibirAvisoDelProveedor.Entrada.class);
        verify(aviso).recibir(entrada.capture());
        assertThat(entrada.getValue().cuerpoCrudo()).isEqualTo(CUERPO);
        assertThat(entrada.getValue().firma()).isEqualTo(FIRMA);
        assertThat(entrada.getValue().timestamp()).isEqualTo("1796904000");
    }

    @Test
    @DisplayName("limite: orden inexistente o cuerpo ilegible responden 200 DESCARTADO con su motivo, no un 4xx")
    void descartado() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.ORDEN_INEXISTENTE, null));
        enviar(CUERPO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESCARTADO"))
                .andExpect(jsonPath("$.motivo").value("no existe la orden de desembolso"));

        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.ILEGIBLE, null));
        enviar("no es json")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESCARTADO"))
                .andExpect(jsonPath("$.motivo").value("el cuerpo no es un aviso legible"));
    }

    @Test
    @DisplayName(
            "invalido: firma invalida o fuera de ventana → 401 sin cuerpo; faltan cabeceras o el timestamp no es un entero → 400, sin llegar al caso de uso")
    void invalidos() throws Exception {
        when(aviso.recibir(any())).thenReturn(new Salida(Resultado.FIRMA_INVALIDA, null));
        enviar(CUERPO)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$").doesNotExist());

        org.mockito.Mockito.clearInvocations(aviso);
        mvc.perform(post(RUTA)
                        .contentType(MediaType.TEXT_PLAIN)
                        .header("X-Timestamp", "1796904000")
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        mvc.perform(post(RUTA)
                        .contentType(MediaType.TEXT_PLAIN)
                        .header("X-Firma", FIRMA)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        mvc.perform(post(RUTA)
                        .contentType(MediaType.TEXT_PLAIN)
                        .header("X-Firma", FIRMA)
                        .header("X-Timestamp", "ayer")
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        verify(aviso, never()).recibir(any());
    }
}
