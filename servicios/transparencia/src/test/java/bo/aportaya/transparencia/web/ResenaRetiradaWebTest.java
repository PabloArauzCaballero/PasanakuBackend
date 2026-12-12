package bo.aportaya.transparencia.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU74EvaluarInsignias;
import bo.aportaya.transparencia.aplicacion.CU75EmitirCertificado;
import bo.aportaya.transparencia.aplicacion.CU76PublicarResena;
import bo.aportaya.transparencia.aplicacion.CU97EvaluarRiesgo;
import bo.aportaya.transparencia.aplicacion.ConsultarEtapasDePersonas;
import bo.aportaya.transparencia.aplicacion.ConsultarPuntaje;
import bo.aportaya.transparencia.aplicacion.ListarEtapas;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H3.S7.M1 · No hay calificaciones entre personas: publicar una resena responde 410 AP-CU76-07 sin tocar el caso de
 * uso, con cualquier sesion valida; sin sesion sigue siendo 401 (la retirada no abre nada a anonimos).
 */
@PruebaWeb(ReputacionController.class)
@MockitoBean(
        types = {
            bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden.class,
            bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.class,
            bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.class,
            bo.aportaya.transparencia.aplicacion.ConsultarPerfilEnGrupo.class,
            ListarEtapas.class,
            ConsultarEtapasDePersonas.class,
            ConsultarPuntaje.class,
            CU70RegistrarEventoReputacion.class,
            CU71RecalcularPuntaje.class,
            CU72SellarBloque.class,
            CU74EvaluarInsignias.class,
            CU75EmitirCertificado.class,
            CU97EvaluarRiesgo.class
        })
class ResenaRetiradaWebTest {

    private static final String CUERPO =
            "{\"grupoId\":\"22222222-2222-4222-8222-222222222222\",\"autorParticipanteId\":\"33333333-3333-4333-8333-333333333333\","
                    + "\"evaluadoUsuarioId\":\"11111111-1111-4111-8111-111111111111\",\"calificacion\":5,"
                    + "\"dimension\":\"PUNTUALIDAD\",\"comentario\":\"Cumplio\",\"cicloCerrado\":true,\"diasDeVentana\":7}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU76PublicarResena cu76;

    @Test
    @DisplayName(
            "correcto · un participante que intenta resenar recibe 410 con el codigo y el caso de uso no se invoca")
    void resenarEs410() throws Exception {
        mvc.perform(post("/reputacion/resenas")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU76-07"));
        verifyNoInteractions(cu76);
    }

    @Test
    @DisplayName("negativo · sin token 401 y sin rol de participante 403: la retirada no cambia la autorizacion")
    void autorizacionIntacta() throws Exception {
        mvc.perform(post("/reputacion/resenas")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/reputacion/resenas")
                        .with(Sesiones.sinPermisos())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
    }
}
