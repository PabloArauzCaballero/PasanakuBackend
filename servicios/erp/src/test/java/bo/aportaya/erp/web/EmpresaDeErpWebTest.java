package bo.aportaya.erp.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Autorizacion negativa de los cinco bloques de la empresa: un permiso vecino no abre ninguno. */
@PruebaWeb(ErpController.class)
class EmpresaDeErpWebTest {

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
    @DisplayName("con un permiso de otra cosa: 403 en libros, banco, flujo, rendiciones y contratos")
    void sinPermiso() throws Exception {
        var ajeno = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        for (var ruta : new String[] {
            "/erp/libros/COMPRAS?anio=2026&mes=12",
            "/erp/banco/extractos",
            "/erp/banco/extractos/" + UUID.randomUUID() + "/cruce",
            "/erp/flujo-de-caja?moneda=BOB",
            "/erp/rendiciones",
            "/erp/contratos"
        }) {
            mvc.perform(get(ruta).with(ajeno)).andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("sin sesión: 401")
    void sinSesion() throws Exception {
        mvc.perform(get("/erp/flujo-de-caja?moneda=BOB")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("el libro de compras no se lee con el permiso de pagar: 403")
    void libroAjeno() throws Exception {
        mvc.perform(get("/erp/libros/{tipo}?anio=2026&mes=12", "COMPRAS")
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("el cruce de un extracto no se lee con el permiso de pagar: 403")
    void cruceAjeno() throws Exception {
        mvc.perform(get("/erp/banco/extractos/{extractoId}/cruce", UUID.randomUUID())
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
    }
}
