package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU245CerrarRestitucion;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRestituciones;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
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

/** CU-245 · dar por perdida la pide Contabilidad y la autoriza Direccion. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class CU245PerdidaWebTest {

    private static final String ID = "eeeeeeee-0000-4000-8000-000000000245";
    private static final String ACTO =
            """
            {"tipo":"ASUMIDA","importe":{"monto":"10.00","moneda":"BOB"},"motivo":"La empresa asume lo que falta","comprobante":"acta 1"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU245CerrarRestitucion cerrar;

    @MockitoBean
    private ConsultarRestituciones consulta;

    @MockitoBean
    private InteresEnLaBilletera interes;

    private static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder ruta, String cuerpo) {
        return ruta.header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName(
            "Dado alguien de Tesorería · Cuando intenta pedir que se dé por perdida una plata · Entonces recibe 403 y no se guarda nada: la pide Contabilidad y la autoriza Dirección")
    void tesoreriaNoPideLaPerdida() throws Exception {
        mvc.perform(con(post("/contabilidad/restituciones/{reversoId}/actos", ID), ACTO)
                        .with(Sesiones.como("BACKOFFICE", "TESORERIA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cerrar);
    }

    @Test
    @DisplayName(
            "Dado un pedido de dar por perdida una plata · Cuando Contabilidad intenta autorizarlo · Entonces recibe 403: hace falta Dirección")
    void contabilidadNoAutorizaLaPerdida() throws Exception {
        var pedido = mock(ActoDeRestitucion.class);
        when(pedido.tipo()).thenReturn(Tipo.ASUMIDA);
        when(cerrar.ver(any(), any())).thenReturn(pedido);
        mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/autorizacion", ID), "{}")
                        .with(Sesiones.como("BACKOFFICE", "RESTITUCION_AUTORIZAR")))
                .andExpect(status().isForbidden());
        verify(cerrar, never()).autorizar(any(), any(), any(), any());
    }

    @Test
    @DisplayName(
            "Dado un pago registrado que espera autorización · Cuando Dirección intenta autorizarlo · Entonces recibe 403: lo aprueba Contabilidad")
    void direccionNoAutorizaUnPago() throws Exception {
        var pedido = mock(ActoDeRestitucion.class);
        when(pedido.tipo()).thenReturn(Tipo.PAGO);
        when(cerrar.ver(any(), any())).thenReturn(pedido);
        mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/autorizacion", ID), "{}")
                        .with(Sesiones.como("BACKOFFICE", "RESTITUCION_ASUMIR")))
                .andExpect(status().isForbidden());
        verify(cerrar, never()).autorizar(any(), any(), any(), any());
    }
}
