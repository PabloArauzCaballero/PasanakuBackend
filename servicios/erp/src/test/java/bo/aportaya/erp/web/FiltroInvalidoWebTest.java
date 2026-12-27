package bo.aportaya.erp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Pagina;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-105 · El rechazo de un filtro llega con el codigo de su caso de uso. */
@PruebaWeb(ErpController.class)
class FiltroInvalidoWebTest {

    private static final UUID ID = UUID.fromString("f0000000-0000-4000-8000-000000000061");
    private static final UUID OTRO = UUID.fromString("f0000000-0000-4000-8000-000000000062");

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

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("422: el filtro invalido llega con el codigo del CU (AP-CU105-04), no como 500 ni como lista vacia")
    void filtroInvalido() throws Exception {
        when(listados.activos(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(105, 4), "Filtro de listado invalido."));

        mvc.perform(get("/erp/activos")
                        .param("antesDe", "2026-03-01")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_ACTIVOS_FIJOS")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU105-04"));
    }

    @Test
    @DisplayName("200: quien solo paga no lee las facturas sin aprobar ni las anuladas; quien las carga, si")
    void quienSoloPagaLeeLoAprobado() throws Exception {
        when(listados.facturas(any(), any())).thenReturn(new Pagina<>(List.of(), Optional.empty(), Optional.empty()));
        var tesoreria = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        mvc.perform(get("/erp/facturas-de-proveedor").with(tesoreria)).andExpect(status().isOk());
        mvc.perform(get("/erp/facturas-de-proveedor?estados=REGISTRADA,PAGADA").with(tesoreria))
                .andExpect(status().isOk());
        mvc.perform(get("/erp/facturas-de-proveedor?estados=REGISTRADA,ANULADA").with(tesoreria))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/erp/facturas-de-proveedor?estados=REGISTRADA")
                        .with(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")))
                .andExpect(status().isOk());

        ArgumentCaptor<Filtro<LocalDate>> filtro = ArgumentCaptor.captor();
        verify(listados, times(3)).facturas(filtro.capture(), any());
        assertThat(filtro.getAllValues())
                .extracting(Filtro::estados)
                .containsExactly(
                        List.of("APROBADA", "PAGADA_PARCIAL", "PAGADA"), List.of("PAGADA"), List.of("REGISTRADA"));
    }
}
