package bo.aportaya.transparencia.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden;
import bo.aportaya.transparencia.aplicacion.ConsultarEtapasDePersonas;
import bo.aportaya.transparencia.aplicacion.ConsultarPerfilEnGrupo;
import bo.aportaya.transparencia.aplicacion.ConsultarPuntaje;
import bo.aportaya.transparencia.aplicacion.ListarEtapas;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-137 · ADR-059 · La ruta de SOLO SERVICIO con la calificacion para ordenar el cobro: el contrato de la respuesta
 * (importes como cadena de dos decimales, nulos sin historial) y la matriz negativa (ninguna sesion de persona, ningun
 * backoffice, ningun otro servicio, sin token; ninguno llega al caso). Datos sinteticos.
 */
@PruebaWeb(ReputacionController.class)
@MockitoBean(
        types = {
            CU70RegistrarEventoReputacion.class,
            CU71RecalcularPuntaje.class,
            CU72SellarBloque.class,
            CU74EvaluarInsignias.class,
            CU75EmitirCertificado.class,
            CU76PublicarResena.class,
            CU97EvaluarRiesgo.class,
            bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.class,
            bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.class,
            ConsultarPerfilEnGrupo.class,
            ConsultarPuntaje.class,
            ListarEtapas.class,
            ConsultarEtapasDePersonas.class
        })
class CalificacionesParaOrdenWebTest {

    private static final String RUTA = "/reputacion/calificaciones/de-personas";
    private static final UUID ANA = UUID.fromString("e3000000-0000-4000-8000-0000000000a1");
    private static final UUID BETO = UUID.fromString("e3000000-0000-4000-8000-0000000000b2");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarCalificacionesParaOrden calificaciones;

    @Test
    @DisplayName(
            "SERVICIO_GRUPOS · puntaje y factores como cadena de dos decimales; sin historial, nulos y sin factores")
    void paraElServicio() throws Exception {
        when(calificaciones.ejecutar(any(), any()))
                .thenReturn(List.of(
                        new ConsultarCalificacionesParaOrden.Calificacion(
                                ANA,
                                true,
                                new BigDecimal("712.4"),
                                "v1",
                                OffsetDateTime.parse("2026-11-30T12:00:00Z"),
                                List.of(new ConsultarCalificacionesParaOrden.Factor(
                                        "PUNTUALIDAD", new BigDecimal("-12.5")))),
                        new ConsultarCalificacionesParaOrden.Calificacion(BETO, false, null, null, null, List.of())));

        mvc.perform(get(RUTA)
                        .param("usuarioId", ANA.toString(), BETO.toString())
                        .with(Sesiones.como("SERVICIO_GRUPOS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].usuarioId").value(ANA.toString()))
                .andExpect(jsonPath("$[0].tieneHistorial").value(true))
                .andExpect(jsonPath("$[0].puntaje").value("712.40"))
                .andExpect(jsonPath("$[0].modeloVersion").value("v1"))
                .andExpect(jsonPath("$[0].factores[0].codigo").value("PUNTUALIDAD"))
                .andExpect(jsonPath("$[0].factores[0].contribucion").value("-12.50"))
                .andExpect(jsonPath("$[1].tieneHistorial").value(false))
                .andExpect(jsonPath("$[1].puntaje").doesNotExist())
                .andExpect(jsonPath("$[1].factores.length()").value(0));
    }

    @Test
    @DisplayName("403 a toda sesion de persona, a backoffice y a otro servicio; 401 sin token; ninguno llega al caso")
    void soloElServicioDeGrupos() throws Exception {
        String id = ANA.toString();
        for (String rol : List.of("PARTICIPANTE", "ORGANIZADOR", "SOPORTE", "AUDITORIA_LEER", "SERVICIO_ENTREGAS")) {
            mvc.perform(get(RUTA).param("usuarioId", id).with(Sesiones.como(rol)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.puntaje").doesNotExist());
        }
        mvc.perform(get(RUTA).param("usuarioId", id)).andExpect(status().isUnauthorized());
        verifyNoInteractions(calificaciones);
    }

    @Test
    @DisplayName("400 sin personas o con un identificador que no es UUID, sin llegar al caso")
    void entradaInvalida() throws Exception {
        mvc.perform(get(RUTA).with(Sesiones.como("SERVICIO_GRUPOS"))).andExpect(status().isBadRequest());
        mvc.perform(get(RUTA).param("usuarioId", "no-es-uuid").with(Sesiones.como("SERVICIO_GRUPOS")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(calificaciones);
    }

    @Test
    @DisplayName("pacto · productor: la ruta real responde los campos que grupos asume en su pacto")
    void cumpleElPactoDeGrupos() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) p = p.getParent();
        assertThat(p).as("se encontro " + PACTO).isNotNull();
        JsonNode pacto = new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
        when(calificaciones.ejecutar(any(), any()))
                .thenReturn(List.of(new ConsultarCalificacionesParaOrden.Calificacion(
                        ANA,
                        true,
                        new BigDecimal("712.40"),
                        "v1",
                        OffsetDateTime.parse("2026-11-30T12:00:00Z"),
                        List.of(new ConsultarCalificacionesParaOrden.Factor(
                                "PUNTUALIDAD_DE_APORTE", new BigDecimal("712.40"))))));

        var resultado = mvc.perform(get(RUTA).param("usuarioId", ANA.toString()).with(Sesiones.como("SERVICIO_GRUPOS")))
                .andExpect(status().isOk());
        for (JsonNode campo :
                pacto.path("interacciones").get(0).path("respuesta").path("campos")) {
            resultado.andExpect(jsonPath("$[0]." + campo.asText()).exists());
        }
        int prohibido = pacto.path("interacciones")
                .get(1)
                .path("respuesta")
                .path("estado")
                .asInt();
        mvc.perform(get(RUTA).param("usuarioId", ANA.toString()).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().is(prohibido));
    }

    private static final String PACTO = "contratos/pactos/grupos-transparencia-calificaciones.json";
}
