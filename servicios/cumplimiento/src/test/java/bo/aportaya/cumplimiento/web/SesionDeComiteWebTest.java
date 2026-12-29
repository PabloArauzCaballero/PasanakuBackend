package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.AccionesDeCumplimiento;
import bo.aportaya.cumplimiento.aplicacion.AccionesDeCumplimiento.Resultado;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato;
import bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes;
import bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo;
import bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.EntradaSesion;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.SalidaActa;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-94 por HTTP (carril A · H9.S1.M4): permiso GOBIERNO_SESIONAR, 201/200, cuerpo cerrado y rechazos con código. */
@PruebaWeb({UifController.class, CumplimientoController.class})
@Import(AccionesDeCumplimientoWeb.class)
class SesionDeComiteWebTest {
    private static final UUID ID = UUID.fromString("c9000000-0000-4000-8000-000000000043");
    private static final String CLAVE = "c9000000-0000-4000-8000-0000000000aa";
    private static final String ENVIO =
            """
            {"periodo":"2026-05","catalogoCodigo":"PCC01","canal":"PORTAL_WEB","numeroConstancia":"C-1",
             "aceptadoPorElOrganismo":true,"reintentos":0}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private OperacionesUifWeb operacionesUif;

    @MockitoBean
    private AccionesDeCumplimiento acciones;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private AfectadosPorIncidenteWeb afectadosPorIncidente;

    @MockitoBean
    private CU02ElevarDiligencia cu02;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02Segunda;

    @MockitoBean
    private CU03DeclararPep cu03;

    @MockitoBean
    private CU05AceptarContrato cu05;

    @MockitoBean
    private CU05ConsultarContratosVigentes contratosVigentes;

    @MockitoBean
    private CU54RegistrarRiesgoOperativo cu54;

    @MockitoBean
    private CU55GestionarIncidente cu55;

    @MockitoBean
    private ConsultarBandejasLft bandejas;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    private ResultActions pedir(String ruta, String cuerpo, String rol, String... permisos) throws Exception {
        return mvc.perform(post(ruta)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)
                .with(Sesiones.como(rol, permisos)));
    }

    private static final String SESION =
            """
            {"comiteTipo":"CUMPLIMIENTO","numeroDeActa":"A-1","fechaSesion":"2026-07-01",
             "asistentes":[{"usuarioId":"%1$s","rol":"DIRECTORIO"}],
             "votos":[{"asunto":0,"usuarioId":"%1$s","voto":"A_FAVOR"}],
             "asuntos":[{"referenciaTipo":"POLITICA","resumen":"Politica","decision":"POSPONER","fundamento":"Falta el anexo"}],
             "hashDocumento":"%2$s"}"""
                    .formatted(ID, "a".repeat(64));

    private static SalidaActa acta() {
        return new SalidaActa(ID, true, true, 0, 1, java.util.List.of(), null);
    }

    @Test
    @DisplayName("201: GOBIERNO_SESIONAR registra la sesión del comité y el actor sale de la sesión")
    void sesionaComite() throws Exception {
        when(acciones.sesionarComite(any(), any())).thenReturn(new Resultado<>(acta(), true));

        pedir("/cumplimiento/comites/sesiones", SESION, "OFICIAL_CUMPLIMIENTO", "GOBIERNO_SESIONAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.actaId").value(ID.toString()))
                .andExpect(jsonPath("$.asuntosPospuestos").value(1));
        var capturada = ArgumentCaptor.forClass(EntradaSesion.class);
        verify(acciones).sesionarComite(capturada.capture(), any());
        assertThat(capturada.getValue().numeroDeActa()).isEqualTo("A-1");
        assertThat(capturada.getValue().asuntos()).hasSize(1);
        assertThat(capturada.getValue().decisionesJson()).contains("POSPONER");
    }

    @Test
    @DisplayName("200: repetir la misma sesión devuelve el acta que ya hay")
    void sesionRepetida() throws Exception {
        when(acciones.sesionarComite(any(), any())).thenReturn(new Resultado<>(acta(), false));

        pedir("/cumplimiento/comites/sesiones", SESION, "OFICIAL_CUMPLIMIENTO", "GOBIERNO_SESIONAR")
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("403: sin GOBIERNO_SESIONAR no se sesiona, aunque el rol sea el del oficial")
    void sinPermiso() throws Exception {
        pedir("/cumplimiento/comites/sesiones", SESION, "OFICIAL_CUMPLIMIENTO").andExpect(status().isForbidden());
        pedir("/cumplimiento/comites/sesiones", SESION, Sesiones.ROL_SIN_NADA).andExpect(status().isForbidden());
        verifyNoInteractions(acciones);
    }

    @Test
    @DisplayName("401: sin sesión no se sesiona")
    void sinSesion() throws Exception {
        mvc.perform(post("/cumplimiento/comites/sesiones")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SESION))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(acciones);
    }

    @Test
    @DisplayName(
            "400: un actor o un campo no declarado en el cuerpo se rechaza; también una decisión fuera del contrato")
    void cuerpoInvalido() throws Exception {
        pedir(
                        "/cumplimiento/comites/sesiones",
                        SESION.replace("\"hashDocumento\"", "\"elaboradaPor\":\"" + ID + "\",\"hashDocumento\""),
                        "OFICIAL_CUMPLIMIENTO",
                        "GOBIERNO_SESIONAR")
                .andExpect(status().isBadRequest());
        pedir(
                        "/cumplimiento/comites/sesiones",
                        SESION.replace("POSPONER", "EJECUTAR"),
                        "OFICIAL_CUMPLIMIENTO",
                        "GOBIERNO_SESIONAR")
                .andExpect(status().isBadRequest());
        pedir(
                        "/cumplimiento/comites/sesiones",
                        SESION.replace("a".repeat(64), "no-es-un-hash"),
                        "OFICIAL_CUMPLIMIENTO",
                        "GOBIERNO_SESIONAR")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(acciones);
    }

    @Test
    @DisplayName("422: la falta de quórum sale con AP-CU94-01, nunca como 500")
    void sinQuorumEs422() throws Exception {
        when(acciones.sesionarComite(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(94, 1), "Sesionaron menos que el minimo."));

        pedir("/cumplimiento/comites/sesiones", SESION, "OFICIAL_CUMPLIMIENTO", "GOBIERNO_SESIONAR")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU94-01"));
    }
}
