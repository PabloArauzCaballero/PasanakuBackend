package bo.aportaya.erp.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Pagina;
import bo.aportaya.erp.aplicacion.FilasDeErp;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-102 · el contrato HTTP de la lista de proveedores: quien la lee, y que el documento no sale entero. */
@PruebaWeb(ErpController.class)
class ProveedoresWebTest {

    private static final UUID ID = UUID.fromString("f0000000-0000-4000-8000-000000000061");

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
    private CU106DescargarEstadoFinanciero descarga;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros generados;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto opciones;

    @MockitoBean
    private ConsultarListadosDeErp listados;

    @Test
    @DisplayName("200: proveedores con el final del documento y nunca entero; una busqueda de una letra es 400")
    void proveedores() throws Exception {
        var fila = new FilasDeErp.Proveedor(
                ID, "Imprenta SRL", Optional.of("123"), "ACTIVO", false, OffsetDateTime.parse("2026-03-01T15:00:00Z"));
        when(listados.proveedores(eq(Optional.of("impr")), any(), any()))
                .thenReturn(new Pagina<>(List.of(fila), Optional.empty(), Optional.empty()));

        mvc.perform(get("/erp/proveedores")
                        .param("buscar", "impr")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].razonSocial").value("Imprenta SRL"))
                .andExpect(jsonPath("$.items[0].documentoFinal").value("123"))
                .andExpect(jsonPath("$.items[0].numeroDocumento").doesNotExist());
        mvc.perform(get("/erp/proveedores")
                        .param("buscar", "i")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_COMPRAS")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/erp/proveedores").with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
    }
}
