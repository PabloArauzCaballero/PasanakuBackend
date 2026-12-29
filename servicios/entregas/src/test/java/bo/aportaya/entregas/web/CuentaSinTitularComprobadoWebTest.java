package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-18 · cuando `kyc` no contesta si el titular coincide: 503 para reintentar, nunca «no coincide». */
@PruebaWeb(CuentasBancariasController.class)
class CuentaSinTitularComprobadoWebTest {

    private static final String CUERPO =
            """
            {"tipoCuenta":"AHORRO","entidadFinanciera":"Banco Nacional",
             "numeroCuenta":"1234567890123456",
             "titularNombre":"Bruno Prueba","titularDocumento":"1234567","moneda":"BOB"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private TitularDeLaBilletera titular;

    /** P-25: el controlador lo inyecta; aca no se ejercita (ver {@code VerificacionPorOperadorWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador verificacionPorOperador;

    /** CORR-A H2: el controlador los inyecta; aca no se ejercitan (ver {@code CuentaDeCobroWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro consultarMiCuentaDeCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba verificacionDeCuentaDePrueba;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir porDecidir;

    @Test
    @DisplayName("CU-18 · AP-CU18-21: si no se pudo comprobar el titular, 503 para reintentar y no se toca la cuenta")
    void titularSinComprobar() throws Exception {
        var sinComprobar = new ServicioNoDisponible(CodigoError.de(18, 21), "No pudimos comprobar el titular.", 60);
        when(titular.esElMismo(any(), any(), any())).thenThrow(sinComprobar);

        mvc.perform(post("/cuentas-bancarias")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-21"));
        verify(cu18, never()).registrar(any(), any());
        verify(confirmadas, never()).registrar(any(), any(), any());
    }
}
