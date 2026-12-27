package bo.aportaya.erp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** CU-102 · Quien reconfirma un documento sin autor lo dicta el token, no el cuerpo (R-CTB-15). */
@PruebaWeb(ErpController.class)
class ReconfirmarAutorWebTest {

    private static final UUID PROVEEDOR = UUID.fromString("f0000000-0000-4000-8000-000000000011");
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

    @Test
    @DisplayName("204 · reconfirma el sujeto del token; un cuerpo que nombre a otra persona se rechaza con 400")
    void reconfirmaElSujetoDelToken() throws Exception {
        var compras = Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_COMPRAS");
        reconfirmar(compras, "{\"motivo\":\"Revise el contrato\"}").andExpect(status().isNoContent());

        var sesion = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(autores)
                .reconfirmar(
                        org.mockito.ArgumentMatchers.eq(
                                bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor.Tipo.PROVEEDOR),
                        org.mockito.ArgumentMatchers.eq(PROVEEDOR),
                        org.mockito.ArgumentMatchers.eq("Revise el contrato"),
                        sesion.capture());
        assertThat(sesion.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);

        reconfirmar(compras, "{\"motivo\":\"x\",\"reconfirmadaPor\":\"" + PROVEEDOR + "\"}")
                .andExpect(status().isBadRequest());
        reconfirmar(compras, "{}").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401 y 403 · sin token, o solo con el permiso de pagar, no se reconfirma ni se ve la lista")
    void noReconfirmaSinPermiso() throws Exception {
        mvc.perform(post("/erp/documentos-sin-autor/{tipo}/{id}/reconfirmacion", "PROVEEDOR", PROVEEDOR)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        var tesoreria = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        reconfirmar(tesoreria, "{\"motivo\":\"x\"}").andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/erp/documentos-sin-autor")
                        .with(tesoreria))
                .andExpect(status().isForbidden());

        verifyNoInteractions(autores);
    }

    private ResultActions reconfirmar(
            org.springframework.test.web.servlet.request.RequestPostProcessor sesion, String cuerpo) throws Exception {
        return mvc.perform(post("/erp/documentos-sin-autor/{tipo}/{id}/reconfirmacion", "PROVEEDOR", PROVEEDOR)
                .with(sesion)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }
}
