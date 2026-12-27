package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.ActoDeOperador;
import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.CuentaPorDecidir;
import bo.aportaya.entregas.dominio.RechazoPrevio;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-18 · {@code GET /cuentas-bancarias/{cuentaId}/verificacion-operador} (7.0.0): quien la ve, la forma de la salida y el 409 de la
 * decision sobre una cuenta que cambio. Con base real, en {@code CU18DecidirLoQueSeVioTest}.
 */
@PruebaWeb(CuentasBancariasController.class)
class CuentaPorVerificarWebTest {

    private static final UUID CUENTA = UUID.fromString("c1800000-0000-4000-8000-000000000001");
    private static final String RUTA = "/cuentas-bancarias/" + CUENTA + "/verificacion-operador";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RevisarCuentaPorDecidir porDecidir;

    @MockitoBean
    private CU18VerificarPorOperador verificacion;

    @MockitoBean
    private CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private TitularDeLaBilletera titular;

    @MockitoBean
    private CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private ConsultarMiCuentaDeCobro miCuenta;

    @MockitoBean
    private VerificacionDeCuentaDePrueba prueba;

    @Test
    @DisplayName("rechaza · sin token 401; sin VERIFICACION_RESOLVER 403, y no se lee nada")
    void sinPermiso() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA).with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(porDecidir);
    }

    @Test
    @DisplayName("la cuenta por decidir va con su huella y sin el nombre, el documento ni el hash del número")
    void laMuestra() throws Exception {
        var cuenta = new CuentaPorDecidir(
                CUENTA,
                UUID.randomUUID(),
                "hash-del-numero",
                "****6677",
                "Banco 4055566677",
                "AHORRO",
                "BOB",
                "Titular Sintetico",
                "6100200",
                "EN_REVISION",
                null);
        when(porDecidir.ver(eq(CUENTA), any(), any()))
                .thenReturn(new RevisarCuentaPorDecidir.Vista(
                        cuenta,
                        Optional.of(new RechazoPrevio("No coincide el banco", "Banco viejo", "CORRIENTE", null))));
        mvc.perform(get(RUTA).with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroEnmascarado").value("****6677"))
                .andExpect(jsonPath("$.entidadFinanciera").value("Banco •••"))
                .andExpect(jsonPath("$.tipoCuenta").value("AHORRO"))
                .andExpect(jsonPath("$.moneda").value("BOB"))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.huella").value(cuenta.huella()))
                .andExpect(jsonPath("$.rechazoPrevio.motivo").value("No coincide el banco"))
                .andExpect(jsonPath("$.rechazoPrevio.entidadFinanciera").value("Banco viejo"))
                .andExpect(jsonPath("$.rechazoPrevio.tipoCuenta").value("CORRIENTE"))
                .andExpect(jsonPath("$.rechazoPrevio.moneda").doesNotExist())
                .andExpect(content().string(Matchers.not(Matchers.containsString("Sintetico"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("6100200"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("hash-del-numero"))));
    }

    @Test
    @DisplayName(
            "rechaza · no operador 403 AP-CU18-11 · no existe 404 AP-CU18-04 · ya decidida 409 AP-CU18-12 · la rechazó quien mira 403 AP-CU18-15")
    void codigos() throws Exception {
        when(porDecidir.ver(any(), any(), any()))
                .thenThrow(new ActoDeOperador.SoloOperador(CodigoError.de(18, 11)))
                .thenThrow(new CU18VerificarPorOperador.CuentaNoEncontrada(CUENTA))
                .thenThrow(new CU18VerificarPorOperador.YaDecidida(CUENTA, "VERIFICADA"))
                .thenThrow(new CU18VerificarPorOperador.MismoOperadorQueRechazo());
        for (var esperado :
                new Object[][] {{403, "AP-CU18-11"}, {404, "AP-CU18-04"}, {409, "AP-CU18-12"}, {403, "AP-CU18-15"}}) {
            mvc.perform(get(RUTA).with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                    .andExpect(status().is((int) esperado[0]))
                    .andExpect(jsonPath("$.codigo").value(esperado[1]));
        }
    }

    @Test
    @DisplayName("rechaza · decidir una cuenta que cambió desde que se miró es 409 AP-CU18-20")
    void cambio() throws Exception {
        when(verificacion.decidir(any(), any(), any(), any())).thenThrow(new RevisarCuentaPorDecidir.CuentaCambiada());
        mvc.perform(post(RUTA)
                        .with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFICADA\",\"motivo\":\"Comprobante bancario revisado\","
                                + "\"evidenciaMfa\":\"jwt\",\"huellaRevisada\":\"" + "a".repeat(64) + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-20"));
    }
}
