package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado;
import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.QrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.QrEmitido;
import bo.aportaya.nucleofinanciero.dominio.MiRetiro;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Las simulaciones de dinero (2.2.0): lo que solo se ve en HTTP. El camino real esta en las pruebas de CU-11 y CU-12. */
@PruebaWeb(PagosDePruebaController.class)
class PagosDePruebaControllerWebTest {

    private static final UUID ORDEN = UUID.fromString("eeeeeeee-0000-4000-8000-000000000011");
    private static final String CLAVE = "eeeeeeee-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DesembolsoDePrueba desembolso;

    @MockitoBean
    private QrDeNegocioDePrueba negocio;

    private static MockHttpServletRequestBuilder terminar(String cuerpo, String... permisos) {
        return post("/pagos-de-prueba/retiros/{ordenId}/desembolso", ORDEN)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)
                .with(Sesiones.como("PARTICIPANTE", permisos));
    }

    private static MockHttpServletRequestBuilder qr(String... permisos) {
        return post("/pagos-de-prueba/qr-de-negocio")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .with(Sesiones.como("PARTICIPANTE", permisos));
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("desembolso de prueba · 200 con el retiro terminado y el destino enmascarado")
    void termina() throws Exception {
        when(desembolso.disponible()).thenReturn(true);
        when(desembolso.terminar(eq(ORDEN), eq(true), any()))
                .thenReturn(new MiRetiro(
                        ORDEN,
                        "PAGADA",
                        bob("100.00"),
                        bob("2.00"),
                        bob("98.00"),
                        OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                        Optional.of(OffsetDateTime.parse("2026-12-25T12:01:00Z")),
                        "Banco Sintetico",
                        "****4321"));

        mvc.perform(terminar("{\"resultado\":\"PAGADO\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.montoNeto.monto").value("98.00"))
                .andExpect(jsonPath("$.destino.enmascarado").value("****4321"));
    }

    @Test
    @DisplayName("desembolso de prueba · retiro ajeno 404; ya terminado de otra forma 422; resultado inventado 400")
    void noTermina() throws Exception {
        when(desembolso.disponible()).thenReturn(true);
        when(desembolso.terminar(eq(ORDEN), eq(false), any()))
                .thenThrow(new RetiroNoEncontrado(ORDEN))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(11, 19), "Ese retiro ya esta PAGADA."));

        mvc.perform(terminar("{\"resultado\":\"RECHAZADO\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isNotFound());
        mvc.perform(terminar("{\"resultado\":\"RECHAZADO\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU11-19"));
        mvc.perform(terminar("{\"resultado\":\"INVENTADO\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sin doble de prueba las dos rutas son 404 como una inexistente; con solo BILLETERA_VER, 403")
    void sinDoble() throws Exception {
        mvc.perform(terminar("{\"resultado\":\"PAGADO\"}", "BILLETERA_OPERAR"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
        mvc.perform(qr("BILLETERA_OPERAR"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
        mvc.perform(terminar("{\"resultado\":\"PAGADO\"}", "BILLETERA_VER")).andExpect(status().isForbidden());
        mvc.perform(qr("BILLETERA_VER")).andExpect(status().isForbidden());
        verify(desembolso, never()).terminar(any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
        verify(negocio, never()).emitir(any(), any(), any());
    }

    @Test
    @DisplayName("QR del negocio de prueba · 201 con su contenido, sin importe si no se lo pidio")
    void qrDeNegocio() throws Exception {
        when(negocio.disponible()).thenReturn(true);
        when(negocio.emitir(any(), any(), any()))
                .thenReturn(new QrEmitido(ORDEN, "PSNK1.A.B", "ESTATICO", Optional.empty(), Optional.empty()));

        mvc.perform(qr("BILLETERA_OPERAR"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contenido").value("PSNK1.A.B"))
                .andExpect(jsonPath("$.modalidad").value("ESTATICO"));
    }
}
