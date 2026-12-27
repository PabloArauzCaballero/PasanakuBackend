package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar;
import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar.Pagina;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.CuentaEnEspera;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-18 · {@code GET /cuentas-bancarias/por-verificar}: contrato HTTP y matriz negativa. Lo que lee de la base, con el rol
 * real, va en {@code CU18CuentasPorVerificarTest}.
 */
@PruebaWeb(CuentasBancariasController.class)
class CuentasPorVerificarWebTest {

    private static final String RUTA = "/cuentas-bancarias/por-verificar";
    private static final UUID CUENTA = UUID.fromString("c0000000-0000-4000-8000-0000000000ab");
    private static final UUID TITULAR = UUID.fromString("c0000000-0000-4000-8000-0000000000ac");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private RevisarCuentaPorDecidir porDecidir;

    @MockitoBean
    private ConsultarMiCuentaDeCobro miCuenta;

    @MockitoBean
    private VerificacionDeCuentaDePrueba prueba;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private CU18VerificarPorOperador porOperador;

    @MockitoBean
    private TitularDeLaBilletera titular;

    @Test
    @DisplayName("CU-18 · sin token 401; un participante o un operador sin VERIFICACION_RESOLVER 403; nada se consulta")
    void negativos() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA).with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(porVerificar);
    }

    @Test
    @DisplayName(
            "CU-18 · 200 con 25 por omision: la cuenta enmascarada y su motivo, sin decir quien es el titular por id")
    void pagina() throws Exception {
        when(porVerificar.pagina(anyInt(), isNull(), isNull(), any(), any()))
                .thenReturn(new Pagina(
                        List.of(new CuentaEnEspera(
                                CUENTA,
                                TITULAR,
                                "EN_REVISION",
                                "Banco",
                                "AHORRO",
                                "BOB",
                                "******6677",
                                "Titular Sintetico",
                                null,
                                "LA_RECHAZO")),
                        null,
                        CUENTA));

        String cuerpo = mvc.perform(get(RUTA).with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].cuentaId").value(CUENTA.toString()))
                .andExpect(jsonPath("$.items[0].numeroEnmascarado").value("******6677"))
                .andExpect(jsonPath("$.items[0].motivoNoPuedeDecidir").value("LA_RECHAZO"))
                .andExpect(jsonPath("$.proximoId").value(CUENTA.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(cuerpo).doesNotContain(TITULAR.toString());
        verify(porVerificar).pagina(eq(25), isNull(), isNull(), any(), any());
    }

    @Test
    @DisplayName("CU-18 · un limite fuera de 1 a 100 se rechaza en el borde, sin consultar")
    void limiteFueraDeRango() throws Exception {
        for (String limite : List.of("0", "101")) {
            mvc.perform(get(RUTA).param("limite", limite).with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                    .andExpect(status().is4xxClientError());
        }
        verifyNoInteractions(porVerificar);
    }

    @Test
    @DisplayName("CU-18 · un cursor a medias (fecha sin id) es 400 AP-VAL-02, sin consultar")
    void cursorAMedias() throws Exception {
        mvc.perform(get(RUTA)
                        .param("despuesDeFecha", "2026-01-01T00:00:00Z")
                        .with(Sesiones.como("BACKOFFICE", "VERIFICACION_RESOLVER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(porVerificar);
    }
}
