package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.ActoDeOperador;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * P-25 · {@code POST /cuentas-bancarias/{cuentaId}/verificacion-operador}: permiso VERIFICACION_RESOLVER, la
 * Idempotency-Key, la lista blanca del cuerpo, los codigos del contrato 2.8.0 y la forma de la salida. El caso de uso
 * es un doble aca (capa web); su comportamiento con base real esta en {@code CU18VerificacionPorOperadorTest}.
 */
@PruebaWeb(CuentasBancariasController.class)
class VerificacionPorOperadorWebTest {

    private static final UUID CUENTA = UUID.fromString("c1800000-0000-4000-8000-000000000001");
    private static final UUID DECISION = UUID.fromString("c1800000-0000-4000-8000-000000000002");
    private static final String CLAVE = "c1800000-0000-4000-8000-0000000000aa";
    private static final String CUERPO =
            "{\"decision\":\"VERIFICADA\",\"motivo\":\"Comprobante bancario revisado\",\"evidenciaMfa\":\"jwt\","
                    + "\"huellaRevisada\":\"" + "a".repeat(64) + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar porVerificar;

    @MockitoBean
    private CU18VerificarPorOperador verificacion;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada confirmadas;

    @MockitoBean
    private CU18RegistrarCuentaDestino cu18;

    @MockitoBean
    private TitularDeLaBilletera titular;

    /** CORR-A H2: el controlador los inyecta; aca no se ejercitan (ver {@code CuentaDeCobroWebTest}). */
    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro consultarMiCuentaDeCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba verificacionDeCuentaDePrueba;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir porDecidir;

    private ResultActions decidir(String cuerpo, String clave, String rol, String... permisos) throws Exception {
        var pedido = post("/cuentas-bancarias/" + CUENTA + "/verificacion-operador")
                .with(Sesiones.como(rol, permisos))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
        if (clave != null) {
            pedido = pedido.header("Idempotency-Key", clave);
        }
        return mvc.perform(pedido);
    }

    @Test
    @DisplayName("rechaza · P-25: sin token 401; sin VERIFICACION_RESOLVER 403 (participante o el permiso de pagar)")
    void sinPermiso() throws Exception {
        mvc.perform(post("/cuentas-bancarias/" + CUENTA + "/verificacion-operador")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        decidir(CUERPO, CLAVE, "PARTICIPANTE", "BILLETERA_OPERAR").andExpect(status().isForbidden());
        decidir(CUERPO, CLAVE, "BACKOFFICE", "ENTREGA_EJECUTAR", "ENTREGA_AUTORIZAR")
                .andExpect(status().isForbidden());
        verifyNoInteractions(verificacion);
    }

    @Test
    @DisplayName("rechaza · P-25: sin Idempotency-Key, decision fuera del enumerado o campos no declarados es 400")
    void cuerpoInvalido() throws Exception {
        decidir(CUERPO, null, "BACKOFFICE", "VERIFICACION_RESOLVER").andExpect(status().isBadRequest());
        decidir(CUERPO.replace("VERIFICADA", "APROBADA"), CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isBadRequest());
        decidir(CUERPO.replace("}", ",\"bloqueadaHasta\":null}"), CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isBadRequest());
        // 7.0.0: sin decir que cuenta se miro, o con algo que no es una huella, no se decide.
        for (String huella : new String[] {"", ",\"huellaRevisada\":null", ",\"huellaRevisada\":\"abc\""}) {
            decidir(
                            "{\"decision\":\"VERIFICADA\",\"motivo\":\"Comprobante bancario revisado\"" + huella + "}",
                            CLAVE,
                            "BACKOFFICE",
                            "VERIFICACION_RESOLVER")
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(verificacion);
    }

    @Test
    @DisplayName("P-25 · 201 con la decision nueva y el fin del enfriamiento; 200 en el reintento (esNueva=false)")
    void decide() throws Exception {
        OffsetDateTime disponible = OffsetDateTime.parse("2026-12-03T12:00:00Z");
        when(verificacion.decidir(eq(CUENTA), any(), eq(CLAVE), any()))
                .thenReturn(new CU18VerificarPorOperador.Salida(CUENTA, DECISION, "VERIFICADA", disponible, true))
                .thenReturn(new CU18VerificarPorOperador.Salida(CUENTA, DECISION, "VERIFICADA", disponible, false));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cuentaId").value(CUENTA.toString()))
                .andExpect(jsonPath("$.verificacionId").value(DECISION.toString()))
                .andExpect(jsonPath("$.estado").value("VERIFICADA"))
                .andExpect(jsonPath("$.disponibleDesde").exists())
                .andExpect(jsonPath("$.esNueva").value(true));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esNueva").value(false));
        verify(verificacion, org.mockito.Mockito.times(2))
                .decidir(
                        eq(CUENTA),
                        eq(new CU18VerificarPorOperador.Entrada(
                                "VERIFICADA", "Comprobante bancario revisado", "jwt", "a".repeat(64))),
                        eq(CLAVE),
                        any());
    }

    @Test
    @DisplayName("rechaza · P-25: no operador 403 AP-CU18-11 · no existe 404 AP-CU18-04 · ya decidida 409 AP-CU18-12"
            + " · clave de otra cuenta 409 AP-CU18-14 · titular 422 AP-CU18-10 · evidencia 422 AP-CU18-09")
    void codigos() throws Exception {
        when(verificacion.decidir(eq(CUENTA), any(), any(), any()))
                .thenThrow(new ActoDeOperador.SoloOperador(CodigoError.de(18, 11)))
                .thenThrow(new CU18VerificarPorOperador.CuentaNoEncontrada(CUENTA))
                .thenThrow(new CU18VerificarPorOperador.YaDecidida(CUENTA, "VERIFICADA"))
                .thenThrow(new CU18VerificarPorOperador.ClaveDeOtraCuenta())
                .thenThrow(new ErrorDeNegocio(CodigoError.de(18, 10), "titular"))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(18, 9), "evidencia"));
        decidir(CUERPO, CLAVE, "PARTICIPANTE", "VERIFICACION_RESOLVER")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-11"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-04"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-12"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-14"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-10"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-09"));
    }

    @Test
    @DisplayName("rechaza · P-25b / R10-30 (2.9.0): quien rechazo revisa 403 AP-CU18-15 · la clave de otro pedido 409"
            + " AP-CU18-16")
    void codigosDeLaRevision() throws Exception {
        when(verificacion.decidir(eq(CUENTA), any(), any(), any()))
                .thenThrow(new CU18VerificarPorOperador.MismoOperadorQueRechazo())
                .thenThrow(new CU18VerificarPorOperador.ClaveDeOtroPedido());
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-15"));
        decidir(CUERPO, CLAVE, "BACKOFFICE", "VERIFICACION_RESOLVER")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU18-16"));
    }

    @Test
    @DisplayName("P-25b (2.9.0) · re-registrar la misma cuenta RECHAZADA responde 200 con estado EN_REVISION (no 500)")
    void reRegistroEnRevision() throws Exception {
        when(confirmadas.registrar(any(), any(), any()))
                .thenReturn(new CU18RegistrarCuentaDestino.SalidaRegistro(
                        CUENTA, "****6677", "EN_REVISION", false, "Banco"));
        when(titular.esElMismo(any(), any(), any())).thenReturn(true);
        mvc.perform(post("/cuentas-bancarias")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"tipoCuenta\":\"AHORRO\",\"entidadFinanciera\":\"Banco\",\"numeroCuenta\":\"4055566677\","
                                        + "\"titularNombre\":\"Titular Sintetico\",\"titularDocumento\":\"6100200\","
                                        + "\"moneda\":\"BOB\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.esNueva").value(false));
    }
}
