package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-18 · confirmar con el segundo factor donde se cobra (6.0.0): lo que solo existe en HTTP. */
@PruebaWeb(CuentasBancariasController.class)
class CuentaPorConfirmarWebTest {

    private static final UUID CUENTA = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final String EN_CLARO = "1234567890123456";

    private static final String CUERPO =
            """
            {"tipoCuenta":"AHORRO","entidadFinanciera":"Banco Nacional",
             "numeroCuenta":"1234567890123456",
             "titularNombre":"Pablo Arauz","titularDocumento":"1234567","moneda":"BOB"}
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

    private org.springframework.test.web.servlet.ResultActions registrar(String cuerpo) throws Exception {
        return mvc.perform(post("/cuentas-bancarias")
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static final UUID PERSONA = UUID.fromString("a0000000-0000-4000-8000-000000000001");

    @Test
    @DisplayName("CU-18 · preparar el registro: lo que se copia en identidad, y nunca el número en claro")
    void prepararRegistro() throws Exception {
        when(titular.esElMismo(any(), any(), any())).thenReturn(true);
        var ligadura = LigaduraDeCuenta.deRegistro(PERSONA, "hash", "Banco Nacional", "AHORRO", "BOB");
        when(confirmadas.prepararRegistro(any(), any()))
                .thenReturn(new CuentaDestinoConfirmada.PorConfirmar("****3456", "Banco", true, ligadura));

        String cuerpo = mvc.perform(post("/cuentas-bancarias/confirmacion")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposito").value("CUENTA_DESTINO"))
                .andExpect(jsonPath("$.hayQueConfirmar").value(true))
                .andExpect(jsonPath("$.ligadura.cuentaBilleteraId").value(PERSONA.toString()))
                .andExpect(jsonPath("$.ligadura.instrumentoDestinoId")
                        .value(ligadura.destinoId().toString()))
                .andExpect(jsonPath("$.ligadura.monto").value("0.00"))
                .andExpect(jsonPath("$.ligadura.moneda").value("BOB"))
                .andExpect(jsonPath("$.ligadura.claveIdempotencia").value("registrar"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        org.assertj.core.api.Assertions.assertThat(cuerpo).doesNotContain(EN_CLARO);
    }

    @Test
    @DisplayName("CU-18 · preparar con un titular que no coincide: AP-CU18-01, sin mirar la cuenta")
    void prepararAjena() throws Exception {
        when(titular.esElMismo(any(), any(), any())).thenReturn(false);
        mvc.perform(post("/cuentas-bancarias/confirmacion")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-01"));
        verifyNoInteractions(confirmadas);
    }

    @Test
    @DisplayName("CU-18 · la evidencia llega al caso de uso, al registrar y al elegir la principal; sin cuerpo, vacía")
    void llegaLaEvidencia() throws Exception {
        when(titular.esElMismo(any(), any(), any())).thenReturn(true);
        when(confirmadas.registrar(any(), any(), any()))
                .thenReturn(
                        new CU18RegistrarCuentaDestino.SalidaRegistro(CUENTA, "****3456", "PENDIENTE", true, "Banco"));
        registrar(CUERPO.replace("\"moneda\"", "\"evidenciaMfa\":\"a.b.c\",\"moneda\""))
                .andExpect(status().isCreated());
        verify(confirmadas).registrar(any(), org.mockito.ArgumentMatchers.eq(java.util.Optional.of("a.b.c")), any());

        var principal = post("/cuentas-bancarias/{id}/principal", CUENTA)
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"));
        mvc.perform(principal).andExpect(status().isOk());
        verify(confirmadas)
                .designarPrincipal(any(), org.mockito.ArgumentMatchers.eq(java.util.Optional.empty()), any());
        mvc.perform(principal.contentType(MediaType.APPLICATION_JSON).content("{\"evidenciaMfa\":\"d.e.f\"}"))
                .andExpect(status().isOk());
        verify(confirmadas)
                .designarPrincipal(any(), org.mockito.ArgumentMatchers.eq(java.util.Optional.of("d.e.f")), any());
    }

    @Test
    @DisplayName("CU-18 · preparar: sin token 401, sin el permiso 403, y no se mira nada")
    void sinPermiso() throws Exception {
        for (String ruta : java.util.List.of(
                "/cuentas-bancarias/confirmacion", "/cuentas-bancarias/" + CUENTA + "/principal/confirmacion")) {
            mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post(ruta)
                            .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(confirmadas);
        verifyNoInteractions(titular);
    }
}
