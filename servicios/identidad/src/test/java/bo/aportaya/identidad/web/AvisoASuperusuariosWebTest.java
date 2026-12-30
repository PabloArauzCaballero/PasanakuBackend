package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios;
import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios.Alarma;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** El contrato HTTP de {@code POST /identidad/avisos/superusuarios}: solo la cuenta del evaluador de alarmas. */
@PruebaWeb(IdentidadController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante.class,
            bo.aportaya.identidad.aplicacion.CU134GestionarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExportarPadron.class,
            bo.aportaya.identidad.aplicacion.CU134LiberarEntrega.class,
            bo.aportaya.identidad.aplicacion.CU134AvisarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ExplicarMedida.class,
            bo.aportaya.identidad.aplicacion.CU134ResolverApelacion.class,
            bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales.class,
            bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente.class,
            bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo.class
        })
class AvisoASuperusuariosWebTest {

    private static final UUID CLAVE = UUID.fromString("33333333-4444-4555-8666-777777777773");
    private static final String CUERPO =
            "{\"alarmas\":[{\"codigo\":\"ALR-16\",\"situacion\":\"DISPARADA\"},{\"codigo\":\"ALR-07\",\"situacion\":\"RESUELTA\",\"prueba\":true}]}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AvisarASuperusuarios avisos;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ProgresoDeTutoriales progreso;

    private ResultActions pedir(RequestPostProcessor quien, String cuerpo) throws Exception {
        return mvc.perform(post("/identidad/avisos/superusuarios")
                .with(quien)
                .header("Idempotency-Key", CLAVE)
                .contentType("application/json")
                .content(cuerpo));
    }

    private static RequestPostProcessor evaluador() {
        return Sesiones.como("SERVICIO_ALARMAS", "ALARMA_EMITIR");
    }

    @Test
    @DisplayName("CU-08 · 202 con a cuántas personas se les manda, y las alarmas llegan juntas")
    void aceptado() throws Exception {
        when(avisos.avisar(any(), any(), any())).thenReturn(3);

        pedir(evaluador(), CUERPO)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.destinatarios").value(3));

        verify(avisos)
                .avisar(
                        eq(CLAVE),
                        eq(List.of(new Alarma("ALR-16", "DISPARADA", false), new Alarma("ALR-07", "RESUELTA", true))),
                        any());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"alarmas\":[]}",
                "{\"alarmas\":[{\"codigo\":\"Fulano debe Bs 100\",\"situacion\":\"DISPARADA\"}]}",
                "{\"alarmas\":[{\"codigo\":\"ALR-16\",\"situacion\":\"OTRA\"}]}",
                "{\"alarmas\":[{\"codigo\":\"ALR-16\",\"situacion\":\"SIGUE\",\"texto\":\"x\"}]}",
                "{\"alarmas\":[{\"codigo\":\"ALR-16\",\"situacion\":\"SIGUE\",\"prueba\":\"quizas\"}]}"
            })
    @DisplayName("CU-08 · 400 si trae algo que no es un código y una situación: ningún texto libre llega al correo")
    void formaMala(String cuerpo) throws Exception {
        pedir(evaluador(), cuerpo).andExpect(status().isBadRequest());
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("CU-08 · 403 sin ALARMA_EMITIR, también para un administrador; 401 sin sesión")
    void soloElEvaluador() throws Exception {
        pedir(Sesiones.como("ADMIN_PLATAFORMA", "ACCESOS_ADMINISTRAR"), CUERPO).andExpect(status().isForbidden());
        pedir(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), CUERPO).andExpect(status().isForbidden());
        mvc.perform(post("/identidad/avisos/superusuarios")
                        .header("Idempotency-Key", CLAVE)
                        .contentType("application/json")
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("CU-08 · pasado el tope del día, 429 con cuánto esperar")
    void tope() throws Exception {
        when(avisos.avisar(any(), any(), any())).thenThrow(new LimiteDeUsoExcedido(Duration.ofHours(2)));

        pedir(evaluador(), CUERPO)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("AP-LIM-01"));
    }
}
