package bo.aportaya.erp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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

/** CU-103 y CU-211 por HTTP: la firma extra y el tope exigen su propio permiso, y el sujeto es el del token. */
@PruebaWeb(ErpController.class)
class CompraGrandeWebTest {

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

    private static final String CONFIRMAR = "{\"resultado\":\"CONFIRMADO\"}";
    private static final String TOPE =
            "{\"monto\":\"8000.00\",\"vigenteDesde\":\"2099-01-01\",\"motivo\":\"Mas agil\"}";

    @Test
    @DisplayName("200, 201 y 204 · con su permiso firma, propone y confirma el sujeto del token")
    void conSuPermiso() throws Exception {
        when(aprobarFactura.aprobarOtraVez(any(), any()))
                .thenReturn(new CU103FacturaDeProveedor.SalidaFactura(
                        DOCUMENTO,
                        "APROBADA",
                        new java.math.BigDecimal("5000.00"),
                        java.math.BigDecimal.ZERO,
                        new java.math.BigDecimal("5000.00")));
        when(topes.proponer(any(), any(), any(), any(), any())).thenReturn(DOCUMENTO);
        when(topes.consultar(any()))
                .thenReturn(new bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra.Topes(
                        java.util.Optional.empty(), "BOB", java.util.List.of()));
        var direccion = Sesiones.como("DIRECCION", "CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE");
        mvc.perform(post("/erp/facturas-de-proveedor/{id}/segunda-aprobacion", DOCUMENTO)
                        .header("Idempotency-Key", CLAVE)
                        .with(direccion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"));
        var sesion = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(aprobarFactura).aprobarOtraVez(eq(DOCUMENTO), sesion.capture());
        assertThat(sesion.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
        enviar(post("/erp/topes-de-compra"), direccion, TOPE.replace("}", ",\"cancelaTopeId\":\"" + DOCUMENTO + "\"}"))
                .andExpect(status().isCreated());
        verify(topes).proponer(any(), any(), any(), eq(java.util.Optional.of(DOCUMENTO)), any());
        enviar(post("/erp/topes-de-compra"), direccion, TOPE.replace("8000.00", "-1.00"))
                .andExpect(status().isBadRequest());
        enviar(post("/erp/topes-de-compra/{id}/resolucion", DOCUMENTO), direccion, CONFIRMAR)
                .andExpect(status().isNoContent());
        verify(topes).resolver(eq(DOCUMENTO), eq(true), any());
        mvc.perform(get("/erp/topes-de-compra").with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_COMPRAS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigente").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @DisplayName("401 y 403 · sin token, o con el permiso de quien carga, aprueba o paga, no firma ni cambia el tope")
    void sinSuPermiso() throws Exception {
        var otros = Sesiones.como(
                "CONTABILIDAD",
                "CONTABILIDAD_ERP_COMPRAS",
                "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR",
                "CONTABILIDAD_ERP_PAGAR");
        mvc.perform(post("/erp/facturas-de-proveedor/{id}/segunda-aprobacion", DOCUMENTO)
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/erp/facturas-de-proveedor/{id}/segunda-aprobacion", DOCUMENTO)
                        .header("Idempotency-Key", CLAVE)
                        .with(otros))
                .andExpect(status().isForbidden());
        enviar(post("/erp/topes-de-compra"), otros, TOPE).andExpect(status().isForbidden());
        enviar(post("/erp/topes-de-compra/{id}/resolucion", DOCUMENTO), otros, CONFIRMAR)
                .andExpect(status().isForbidden());
        mvc.perform(get("/erp/topes-de-compra").with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(aprobarFactura, topes);
    }

    @Test
    @DisplayName(
            "200 y 403 · Direccion lee periodos y lo de la factura que firma; ni cuentas, cobros, anulaciones ni cargar")
    void loQueLeeQuienFirma() throws Exception {
        var direccion = Sesiones.como("DIRECCION", "CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE");
        mvc.perform(get("/erp/facturas-de-proveedor/{id}/archivos", DOCUMENTO).with(direccion))
                .andExpect(status().isOk());
        verify(listados).exigirQuePidaSegundaFirma(eq(DOCUMENTO), any());
        for (String ruta : new String[] {
            "/erp/cuentas-por-cobrar",
            "/erp/terceros/" + DOCUMENTO + "/cuentas",
            "/erp/cuentas-por-cobrar/" + DOCUMENTO + "/cobros",
            "/erp/anulaciones-pendientes",
            "/erp/ordenes-de-compra",
            "/erp/proveedores"
        }) {
            mvc.perform(get(ruta).with(direccion)).andExpect(status().isForbidden());
        }
        enviar(post("/erp/facturas-de-proveedor/{id}/aprobacion", DOCUMENTO), direccion, "{}")
                .andExpect(status().isForbidden());
        verifyNoInteractions(aprobarFactura, cu103, cuentas);
    }

    @Test
    @DisplayName("Quien paga no pasa por el filtro de la segunda firma")
    void quienPagaNoSeAcota() throws Exception {
        mvc.perform(get("/erp/facturas-de-proveedor/{id}/archivos", DOCUMENTO)
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isOk());
        verify(listados, never()).exigirQuePidaSegundaFirma(any(), any());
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
