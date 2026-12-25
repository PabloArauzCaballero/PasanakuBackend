package bo.aportaya.transparencia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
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
 * CU-72 · F4.L5.M52 · {@code sellarBloqueDesdeElMayor}: el cuerpo solo dice que grupo y que periodo. Exige CADENA_SELLAR
 * (leer la bitacora no alcanza), un cuerpo con los hechos de quien llama es un campo no declarado (400) y, si el dueno
 * de los hechos no responde, el caso de uso da 503 reintentable. Tres niveles: correcto (201); limite (el cuerpo sin
 * hechos); invalido (sin permiso, sin token, campo no declarado, dueno caido).
 */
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
class SelloDesdeElMayorWebTest {

    private static final String CLAVE = "e1000000-0000-4000-8000-0000000000ff";
    private static final String GRUPO = "e1000000-0000-4000-8000-000000000001";
    private static final String CUERPO = "{\"grupoId\":\"" + GRUPO + "\",\"motivo\":\"CIERRE_PERIODO\","
            + "\"desde\":\"2026-12-01T00:00:00Z\",\"hasta\":\"2026-12-31T00:00:00Z\"}";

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
    private CU72SellarDesdeElMayor desdeElMayor;

    @MockitoBean
    private CU74EvaluarInsignias cu74;

    @MockitoBean
    private CU75EmitirCertificado cu75;

    @MockitoBean
    private CU76PublicarResena cu76;

    @MockitoBean
    private CU97EvaluarRiesgo cu97;

    private org.springframework.test.web.servlet.ResultActions sellar(
            org.springframework.test.web.servlet.request.RequestPostProcessor sesion, String cuerpo) throws Exception {
        return mvc.perform(post("/reputacion/bloques/desde-el-mayor")
                .with(sesion)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName(
            "correcto · con CADENA_SELLAR y solo grupo y periodo en el cuerpo: 201 con el bloque que sello el caso de uso")
    void sella() throws Exception {
        var bloque = UUID.fromString("e1000000-0000-4000-8000-0000000000b1");
        when(desdeElMayor.sellar(eq(UUID.fromString(GRUPO)), eq("CIERRE_PERIODO"), any(), any(), any()))
                .thenReturn(new CU72SellarBloque.SalidaBloque(
                        bloque, 3L, "a".repeat(64), "b".repeat(64), "c".repeat(64), 2));

        sellar(Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"), CUERPO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bloqueId").value(bloque.toString()))
                .andExpect(jsonPath("$.numeroBloque").value(3))
                .andExpect(jsonPath("$.entidadesSelladas").value(2));
        verifyNoInteractions(cu72);
    }

    @Test
    @DisplayName(
            "limite · un cuerpo con los hechos de quien llama es un campo no declarado: 400 y no llega al caso de uso")
    void noAceptaHechosDelCuerpo() throws Exception {
        sellar(
                        Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"),
                        CUERPO.replace("}", ",\"hechos\":[],\"excepcionesDeConciliacionAbiertas\":0}"))
                .andExpect(status().isBadRequest());
        sellar(Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"), "{}").andExpect(status().isBadRequest());
        verifyNoInteractions(desdeElMayor);
    }

    @Test
    @DisplayName("invalido · AUDITORIA_LEER o SOPORTE no sellan (403), sin token 401; el caso de uso no corre")
    void sinPermiso() throws Exception {
        sellar(Sesiones.como("AUDITOR_INTERNO", "AUDITORIA_LEER"), CUERPO).andExpect(status().isForbidden());
        sellar(Sesiones.como("SOPORTE", "SOPORTE"), CUERPO).andExpect(status().isForbidden());
        sellar(Sesiones.sinPermisos(), CUERPO).andExpect(status().isForbidden());
        mvc.perform(post("/reputacion/bloques/desde-el-mayor")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(desdeElMayor);
    }

    @Test
    @DisplayName("invalido · el dueno de los hechos no responde: 503 reintentable AP-CU72-05 y no se sella")
    void duenoCaido() throws Exception {
        when(desdeElMayor.sellar(any(), any(), any(), any(), any()))
                .thenThrow(
                        new ServicioNoDisponible(CodigoError.de(72, 5), "No pudimos leer los hechos del mayor.", 30));

        sellar(Sesiones.como("SYSTEMS_ADMIN", "CADENA_SELLAR"), CUERPO)
                .andExpect(status().isServiceUnavailable())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .exists("Retry-After"));
    }
}
