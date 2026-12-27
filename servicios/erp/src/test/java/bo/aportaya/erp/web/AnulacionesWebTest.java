package bo.aportaya.erp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-210 · Cada anulacion exige el permiso de quien opera ese documento, y quien pide o confirma sale del token. */
@PruebaWeb(ErpController.class)
class AnulacionesWebTest {

    private static final UUID DOCUMENTO = UUID.fromString("f0000000-0000-4000-8000-000000000011");
    private static final String CLAVE = "f0000000-0000-4000-8000-0000000000ee";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU100AbrirCerrarPeriodo cu100;

    @MockitoBean
    private CU101Presupuestar cu101;

    @MockitoBean
    private CU102AltaDeTercero cu102;

    @MockitoBean
    private CU103FacturaDeProveedor cu103;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103AprobarFactura aprobarFactura;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor autores;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU210AnularDocumento cu210;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra topes;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor cuentas;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura archivos;

    @MockitoBean
    private CU104CobrarCuenta cu104;

    @MockitoBean
    private CU105DepreciarActivo cu105;

    @MockitoBean
    private CU106GenerarEstadoFinanciero cu106;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero descarga;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros generados;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto opciones;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.ConsultarListadosDeErp listados;

    private static final String CONFIRMAR = "{\"resultado\":\"CONFIRMADA\"}";

    @Test
    @DisplayName("201 y 204 · pide y confirma el sujeto del token; un cuerpo que nombre a otra persona se rechaza")
    void elSujetoEsElDelToken() throws Exception {
        when(cu210.pedir(any(), any())).thenReturn(DOCUMENTO);
        var tesoreria = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        enviar(
                        post("/erp/pagos-a-proveedores/{id}/anulacion", DOCUMENTO),
                        tesoreria,
                        "{\"motivo\":\"No salio\",\"caso\":\"NUNCA_SALIO\"}")
                .andExpect(status().isCreated());
        enviar(post("/erp/pagos-a-proveedores/{id}/anulacion/resolucion", DOCUMENTO), tesoreria, CONFIRMAR)
                .andExpect(status().isNoContent());
        enviar(
                        post("/erp/pagos-a-proveedores/{id}/anulacion", DOCUMENTO),
                        tesoreria,
                        "{\"motivo\":\"Importe\",\"caso\":\"DATO_EQUIVOCADO\",\"sinOtraPersona\":true}")
                .andExpect(status().isCreated());
        var pedido = ArgumentCaptor.forClass(bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion.class);
        verify(cu210, org.mockito.Mockito.times(2)).pedir(pedido.capture(), any());
        assertThat(pedido.getAllValues())
                .extracting(bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion::sinOtraPersona)
                .containsExactly(false, true);

        var sesion = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(cu210).resolver(eq(Tipo.PAGO), eq(DOCUMENTO), eq(Resultado.CONFIRMADA), sesion.capture());
        assertThat(sesion.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
        enviar(
                        post("/erp/pagos-a-proveedores/{id}/anulacion/resolucion", DOCUMENTO),
                        tesoreria,
                        "{\"resultado\":\"CONFIRMADA\",\"resueltaPor\":\"" + DOCUMENTO + "\"}")
                .andExpect(status().isBadRequest());
        enviar(post("/erp/pagos-a-proveedores/{id}/anulacion", DOCUMENTO), tesoreria, "{\"motivo\":\"Sin caso\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("201, 204 y 200 · el cobro se pide, se confirma y se lista; el caso de un pago no vale para un cobro")
    void unCobro() throws Exception {
        when(cu210.pedir(any(), any())).thenReturn(DOCUMENTO);
        when(cu210.cobrosDe(any(), any()))
                .thenReturn(java.util.List.of(new bo.aportaya.erp.aplicacion.CU210AnularDocumento.Movimiento(
                        DOCUMENTO,
                        bo.aportaya.plataforma.dominio.Dinero.de("10.00", bo.aportaya.plataforma.dominio.Moneda.BOB),
                        "QR",
                        java.util.Optional.empty(),
                        java.time.OffsetDateTime.parse("2026-12-20T14:00:00Z"),
                        "ANULADO",
                        java.util.Optional.empty(),
                        true,
                        java.util.Optional.empty(),
                        false,
                        false)));
        var cobranza = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR");
        var ruta = "/erp/cobros/{id}/anulacion";
        enviar(post(ruta, DOCUMENTO), cobranza, "{\"motivo\":\"No entro\",\"caso\":\"NUNCA_ENTRO\"}")
                .andExpect(status().isCreated());
        enviar(post(ruta, DOCUMENTO), cobranza, "{\"motivo\":\"No entro\",\"caso\":\"NUNCA_SALIO\"}")
                .andExpect(status().isBadRequest());
        enviar(post(ruta + "/resolucion", DOCUMENTO), cobranza, CONFIRMAR).andExpect(status().isNoContent());
        verify(cu210).resolver(eq(Tipo.COBRO), eq(DOCUMENTO), eq(Resultado.CONFIRMADA), any());
        mvc.perform(get("/erp/cuentas-por-cobrar/{id}/cobros", DOCUMENTO)
                        .with(Sesiones.como("AUDITOR_INTERNO", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].estado").value("ANULADO"))
                .andExpect(jsonPath("$.items[0].anulacionSinAsentar").value(true));
    }

    @Test
    @DisplayName("401 y 403 · sin token, o con el permiso de otro documento, no se pide ni se confirma")
    void permisoDeOtroDocumento() throws Exception {
        String motivo = "{\"motivo\":\"x\"}";
        var cobranza = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR");
        var compras = Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR");
        mvc.perform(json(post("/erp/facturas-de-proveedor/{id}/anulacion", DOCUMENTO), motivo))
                .andExpect(status().isUnauthorized());
        enviar(post("/erp/facturas-de-proveedor/{id}/anulacion", DOCUMENTO), cobranza, motivo)
                .andExpect(status().isForbidden());
        enviar(post("/erp/facturas-de-proveedor/{id}/anulacion/resolucion", DOCUMENTO), cobranza, CONFIRMAR)
                .andExpect(status().isForbidden());
        enviar(
                        post("/erp/pagos-a-proveedores/{id}/anulacion", DOCUMENTO),
                        compras,
                        "{\"motivo\":\"x\",\"caso\":\"NUNCA_SALIO\"}")
                .andExpect(status().isForbidden());
        enviar(post("/erp/pagos-a-proveedores/{id}/anulacion/resolucion", DOCUMENTO), compras, CONFIRMAR)
                .andExpect(status().isForbidden());
        enviar(post("/erp/cuentas-por-cobrar/{id}/anulacion", DOCUMENTO), compras, motivo)
                .andExpect(status().isForbidden());
        enviar(post("/erp/cuentas-por-cobrar/{id}/anulacion/resolucion", DOCUMENTO), compras, CONFIRMAR)
                .andExpect(status().isForbidden());
        String deCobro = "{\"motivo\":\"x\",\"caso\":\"NUNCA_ENTRO\"}";
        var pagos = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        mvc.perform(json(post("/erp/cobros/{id}/anulacion", DOCUMENTO), deCobro))
                .andExpect(status().isUnauthorized());
        enviar(post("/erp/cobros/{id}/anulacion", DOCUMENTO), pagos, deCobro).andExpect(status().isForbidden());
        enviar(post("/erp/cobros/{id}/anulacion/resolucion", DOCUMENTO), pagos, CONFIRMAR)
                .andExpect(status().isForbidden());
        mvc.perform(get("/erp/cuentas-por-cobrar/{id}/cobros", DOCUMENTO).with(pagos))
                .andExpect(status().isForbidden());
        mvc.perform(get("/erp/facturas-de-proveedor/{id}/pagos", DOCUMENTO).with(cobranza))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu210);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, RequestPostProcessor sesion, String cuerpo)
            throws Exception {
        return mvc.perform(json(pedido, cuerpo).with(sesion));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder pedido, String cuerpo) {
        return pedido.header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }
}
