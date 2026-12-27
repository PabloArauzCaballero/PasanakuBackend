package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Archivo;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Pedido;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-134 · Con {@code CUENTA_SUSPENDIDA_BAJA_SU_EXTRACTO} encendido. Apagado: {@link ExtractosControllerWebTest}. */
@PruebaWeb(value = ExtractosController.class)
@TestPropertySource(properties = "aportaya.cuenta-suspendida.bajar-extracto=true")
class ExtractoDeCuentaSuspendidaWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU15DescargarExtracto cu15;

    private ResultActions pedir(RequestPostProcessor sesion) throws Exception {
        return mvc.perform(
                post("/extractos")
                        .with(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"cuentaBilleteraId":"eeeeeeee-0000-4000-8000-000000000001","desde":"2026-11-01",
                                 "hasta":"2026-11-30","formato":"PDF"}
                                """));
    }

    @Test
    @DisplayName("una cuenta suspendida baja el suyo, y solo como propio aunque su rol alcance a otras personas")
    void bajaElSuyo() throws Exception {
        when(cu15.descargar(any(), any())).thenReturn(new Archivo("extracto.pdf", Formato.PDF, new byte[] {1}));

        pedir(Sesiones.restringida("SOPORTE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS"))
                .andExpect(status().isOk());

        var pedido = ArgumentCaptor.forClass(Pedido.class);
        verify(cu15).descargar(pedido.capture(), any());
        assertThat(pedido.getValue().delegado()).isFalse();
    }

    @Test
    @DisplayName("rechaza a la cuenta suspendida sin el permiso de la ruta: 403")
    void sinPermiso() throws Exception {
        pedir(Sesiones.restringida("PARTICIPANTE", "GRUPO_VER")).andExpect(status().isForbidden());
        verifyNoInteractions(cu15);
    }
}
