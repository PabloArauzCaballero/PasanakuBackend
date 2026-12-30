package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU63Acordar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.FrenarVotacion;
import bo.aportaya.grupos.dominio.TipoDeAcuerdo;
import bo.aportaya.grupos.dominio.VotacionParaFrenar;
import bo.aportaya.grupos.dominio.VotacionParaFrenar.Freno;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-63 · buscar y frenar una votacion por abuso, desde el backoffice (condicion 195). */
@PruebaWeb(
        value = AcuerdosController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
class FrenarVotacionWebTest {

    private static final UUID ACUERDO = UUID.fromString("c6300000-0000-4000-8000-000000000001");
    private static final UUID OPERADOR = UUID.fromString("c6300000-0000-4000-8000-000000000002");
    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 27, 12, 0, 0, 0, ZoneOffset.UTC);
    private static final String MOTIVO = "Presionan a una persona para que se vaya";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU63Acordar cu63;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private FrenarVotacion frenar;

    private static MockHttpServletRequestBuilder freno(String cuerpo) {
        return post("/acuerdos/{id}/freno", ACUERDO)
                .header("Idempotency-Key", ACUERDO.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static String con(String motivo) {
        return "{\"motivo\":\"" + motivo + "\"}";
    }

    @Test
    @DisplayName("quien tiene el permiso frena con motivo y recibe quien, cuando y por que")
    void frena() throws Exception {
        when(frenar.frenar(eq(ACUERDO), eq(MOTIVO), any())).thenReturn(new Freno(MOTIVO, OPERADOR, AHORA));

        mvc.perform(freno(con(MOTIVO)).with(Sesiones.como("VOTACION_FRENAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.motivo").value(MOTIVO))
                .andExpect(jsonPath("$.frenadoPor").value(OPERADOR.toString()))
                .andExpect(jsonPath("$.frenadoEn").value("2026-12-27T12:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PARTICIPANTE", "GRUPO_ADMINISTRAR", "AUDITORIA_LEER", "TICKET_ATENDER", "BACKOFFICE"})
    @DisplayName("rechaza con 403 a cualquier otro rol, para buscar y para frenar")
    void otroRol(String permiso) throws Exception {
        mvc.perform(freno(con(MOTIVO)).with(Sesiones.como(permiso))).andExpect(status().isForbidden());
        mvc.perform(get("/acuerdos/votaciones").param("texto", "vecinas").with(Sesiones.como(permiso)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(frenar);
    }

    @Test
    @DisplayName("rechaza con 401 sin sesion")
    void sinSesion() throws Exception {
        mvc.perform(freno(con(MOTIVO))).andExpect(status().isUnauthorized());
        mvc.perform(get("/acuerdos/votaciones").param("texto", "vecinas")).andExpect(status().isUnauthorized());
        verifyNoInteractions(frenar);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"motivo\":null}", "{\"motivo\":\"\"}", "{\"motivo\":\"corto\"}"})
    @DisplayName("rechaza con 400 sin motivo o con uno que no dice nada")
    void sinMotivo(String cuerpo) throws Exception {
        mvc.perform(freno(cuerpo).with(Sesiones.como("VOTACION_FRENAR"))).andExpect(status().isBadRequest());
        mvc.perform(freno(con(" ".repeat(20))).with(Sesiones.como("VOTACION_FRENAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(frenar);
    }

    @Test
    @DisplayName("la busqueda trae las abiertas por omision, con el freno de la que ya se freno")
    void busca() throws Exception {
        when(frenar.buscar(eq("vecinas"), eq(true), any()))
                .thenReturn(List.of(new VotacionParaFrenar(
                        ACUERDO,
                        OPERADOR,
                        "G-1",
                        "Las vecinas",
                        TipoDeAcuerdo.DISOLUCION_ANTICIPADA,
                        "ABIERTO",
                        "Terminar antes",
                        OPERADOR,
                        2,
                        AHORA,
                        AHORA,
                        Optional.of(new Freno(MOTIVO, OPERADOR, AHORA)))));

        mvc.perform(get("/acuerdos/votaciones").param("texto", "vecinas").with(Sesiones.como("VOTACION_FRENAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("DISOLUCION"))
                .andExpect(jsonPath("$[0].votos").value(2))
                .andExpect(jsonPath("$[0].freno.motivo").value(MOTIVO));
        mvc.perform(get("/acuerdos/votaciones").param("texto", "ab").with(Sesiones.como("VOTACION_FRENAR")))
                .andExpect(status().isBadRequest());
    }
}
