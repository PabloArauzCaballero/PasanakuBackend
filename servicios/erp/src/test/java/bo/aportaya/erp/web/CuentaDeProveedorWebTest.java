package bo.aportaya.erp.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.dominio.CuentaBancaria;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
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

/** CU-102 por HTTP: la cuenta bancaria del proveedor se pide con su permiso y su numero no vuelve. */
@PruebaWeb(ErpController.class)
class CuentaDeProveedorWebTest {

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

    private static final String RUTA = "/erp/terceros/{id}/cuentas";
    private static final String CUENTA =
            """
            {"entidadFinanciera":"Banco de Prueba","tipoCuenta":"AHORRO","numeroCuenta":"10009998887777","moneda":"BOB",
             "motivo":"Alta de la cuenta"}
            """;

    @Test
    @DisplayName("201, 204 y 200 · propone y confirma el sujeto del token, y la lista solo trae cuatro digitos")
    void conSuPermiso() throws Exception {
        when(cuentas.proponer(any(), any(), any(), any())).thenReturn(DOCUMENTO);
        when(cuentas.consultar(any(), any()))
                .thenReturn(List.of(new CuentaBancaria(
                        DOCUMENTO,
                        new CuentaBancaria.Datos("Banco de Prueba", "AHORRO", "BOB", "Alta"),
                        "****7777",
                        "PENDIENTE",
                        OffsetDateTime.parse("2026-12-27T12:00:00Z"),
                        true,
                        Optional.empty())));
        var compras = Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_COMPRAS");
        enviar(post(RUTA, DOCUMENTO), compras, CUENTA)
                .andExpect(status().isCreated())
                .andExpect(content().string(not(containsString("10009998887777"))));
        var sesion = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(cuentas).proponer(eq(DOCUMENTO), any(), eq("10009998887777"), sesion.capture());
        assertThat(sesion.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
        enviar(
                        post(RUTA + "/{cuenta}/resolucion", DOCUMENTO, DOCUMENTO),
                        compras,
                        "{\"resultado\":\"CONFIRMADA\",\"numeroCuenta\":\"10009998887777\"}")
                .andExpect(status().isNoContent());
        verify(cuentas).resolver(eq(DOCUMENTO), eq(DOCUMENTO), eq(true), eq("10009998887777"), any());
        mvc.perform(get(RUTA, DOCUMENTO).with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].numeroEnmascarado").value("****7777"))
                .andExpect(jsonPath("$.items[0].estado").value("PENDIENTE"));
    }

    @Test
    @DisplayName("400, 401, 403 y 503 · un numero mal escrito no entra, sin permiso no se propone, y sin llave lo dice")
    void rechazos() throws Exception {
        var compras = Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_COMPRAS");
        enviar(post(RUTA, DOCUMENTO), compras, CUENTA.replace("10009998887777", "1000-999"))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post(RUTA, DOCUMENTO), CUENTA)).andExpect(status().isUnauthorized());
        var tesoreria = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR");
        enviar(post(RUTA, DOCUMENTO), tesoreria, CUENTA).andExpect(status().isForbidden());
        enviar(post(RUTA + "/{cuenta}/resolucion", DOCUMENTO, DOCUMENTO), tesoreria, "{\"resultado\":\"CONFIRMADA\"}")
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA, DOCUMENTO).with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cuentas);
        when(cuentas.proponer(any(), any(), any(), any()))
                .thenThrow(new ServicioNoDisponible(CodigoError.de(102, 14), "Falta la llave.", 3600));
        enviar(post(RUTA, DOCUMENTO), compras, CUENTA)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU102-14"));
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
