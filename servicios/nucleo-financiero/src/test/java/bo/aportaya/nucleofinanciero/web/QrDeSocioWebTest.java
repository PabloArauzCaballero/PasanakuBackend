package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.EmitirQrDeNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.QrEmitido;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-12 · {@code POST /billeteras-de-socio/{socioId}/qr} (2.2.0): el QR para cobrar en el local. */
@PruebaWeb(BilleterasDeSocioController.class)
@MockitoBean(
        types = {
            CU148ConsultarBilleteraDeSocio.class,
            CU149CuentaDelNegocioDeSocio.class,
            CU149RetirarSaldoDelSocio.class
        })
class QrDeSocioWebTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final String CON_IMPORTE =
            "{\"modalidad\":\"DINAMICO\",\"monto\":{\"monto\":\"35.00\",\"moneda\":\"BOB\"}}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EmitirQrDeNegocio emision;

    private static MockHttpServletRequestBuilder emitir(String cuerpo, String rol, String permiso) {
        return post("/billeteras-de-socio/{id}/qr", SOCIO)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)
                .with(Sesiones.como(rol, permiso));
    }

    @Test
    @DisplayName("QR del local · 201 con contenido e importe")
    void emite() throws Exception {
        when(emision.emitir(eq(SOCIO), eq("DINAMICO"), any(), any(), any()))
                .thenReturn(new QrEmitido(
                        SOCIO, "PSNK1.A.B", "DINAMICO", Optional.of(Dinero.de("35.00", Moneda.BOB)), Optional.empty()));

        mvc.perform(emitir(CON_IMPORTE, "ANUNCIANTE", "PORTAL_SOCIO"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contenido").value("PSNK1.A.B"))
                .andExpect(jsonPath("$.monto.monto").value("35.00"));
    }

    @Test
    @DisplayName("QR del local · de un negocio que no representa 404; con rol ATENCION 403")
    void ajeno() throws Exception {
        when(emision.emitir(eq(SOCIO), any(), any(), any(), any()))
                .thenThrow(new ErrorDeSocio(HttpStatus.NOT_FOUND, CodigoError.de(148, 3), "no"))
                .thenThrow(new ErrorDeSocio(HttpStatus.FORBIDDEN, CodigoError.de(148, 1), "rol"));

        mvc.perform(emitir(CON_IMPORTE, "ANUNCIANTE", "PORTAL_SOCIO")).andExpect(status().isNotFound());
        mvc.perform(emitir(CON_IMPORTE, "ANUNCIANTE", "PORTAL_SOCIO")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("QR del local · sin sesion 401; una persona sin portal 403; modalidad inventada 400")
    void bordes() throws Exception {
        mvc.perform(post("/billeteras-de-socio/{id}/qr", SOCIO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CON_IMPORTE))
                .andExpect(status().isUnauthorized());
        mvc.perform(emitir(CON_IMPORTE, "PARTICIPANTE", "BILLETERA_OPERAR")).andExpect(status().isForbidden());
        mvc.perform(emitir("{\"modalidad\":\"OTRA\"}", "ANUNCIANTE", "PORTAL_SOCIO"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(emision);
    }
}
