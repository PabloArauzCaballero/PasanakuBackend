package bo.aportaya.transparencia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** F1.L5.M22 · sellar la cadena exige su permiso propio, no el de leer la bitácora (archivo aparte: el límite es 300 líneas). */
@PruebaWeb(ReputacionController.class)
@MockitoBean(
        types = {
            bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden.class,
            bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.class,
            bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.class,
            bo.aportaya.transparencia.aplicacion.ConsultarPerfilEnGrupo.class,
            ListarEtapas.class,
            ConsultarEtapasDePersonas.class
        })
class SellarCadenaWebTest {

    private static final String CLAVE = "e1000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarPuntaje puntajes;

    @MockitoBean
    private CU70RegistrarEventoReputacion cu70;

    @MockitoBean
    private CU71RecalcularPuntaje cu71;

    @MockitoBean
    private CU72SellarBloque cu72;

    @MockitoBean
    private CU74EvaluarInsignias cu74;

    @MockitoBean
    private CU75EmitirCertificado cu75;

    @MockitoBean
    private CU76PublicarResena cu76;

    @MockitoBean
    private CU97EvaluarRiesgo cu97;

    @Test
    @DisplayName(
            "CU-72 · F1.L5.M22 · leer la bitácora (AUDITORIA_LEER) ya no alcanza para sellar: 403 sin tocar el caso de uso")
    void leerLaBitacoraNoSella() throws Exception {
        mvc.perform(post("/reputacion/bloques")
                        .with(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu72);
    }

    @Test
    @DisplayName(
            "CU-72 · F1.L5.M22 · con CADENA_SELLAR la guardia deja pasar (el cuerpo vacío es 400 por validación, no 403)")
    void conElPermisoPropioPasaLaGuardia() throws Exception {
        mvc.perform(post("/reputacion/bloques")
                        .with(Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu72);
    }

    @Test
    @DisplayName("CU-72 · a mano, un hecho del mayor sin su asientoId es 422 AP-CU72-12; con él, o un ACUERDO, pasa")
    void unHechoDelMayorLlevaSuAsiento() throws Exception {
        String sinAsiento =
                """
                {"grupoId":"%1$s","motivo":"HITO","desde":"2026-12-01T00:00:00Z","hasta":"2026-12-02T00:00:00Z",
                 "excepcionesDeConciliacionAbiertas":0,"hechos":[{"tipoEntidad":"PAGO","entidadId":"%1$s",
                 "ocurridoEn":"2026-12-01T10:00:00Z","campos":{"monto":"1.00"}}]}"""
                        .formatted(CLAVE);
        sellarAMano(sinAsiento)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU72-12"));
        sellarAMano(sinAsiento.replace("\"monto\":\"1.00\"", "\"asientoId\":\"el de Ana\""))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(cu72);

        when(cu72.sellar(any(), any()))
                .thenReturn(new CU72SellarBloque.SalidaBloque(
                        java.util.UUID.randomUUID(), 2, "0".repeat(64), "a".repeat(64), "b".repeat(64), 1));
        sellarAMano(sinAsiento.replace("\"monto\":\"1.00\"", "\"asientoId\":\"" + CLAVE + "\""))
                .andExpect(status().isCreated());
        sellarAMano(sinAsiento.replace("PAGO", "ACUERDO")).andExpect(status().isCreated());
    }

    private org.springframework.test.web.servlet.ResultActions sellarAMano(String cuerpo) throws Exception {
        return mvc.perform(post("/reputacion/bloques")
                .with(Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }
}
