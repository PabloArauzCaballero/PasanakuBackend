package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Analitica;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.PuntoDeTendencia;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.Resena;
import bo.aportaya.publicidad.socios.dominio.OpinionesDelSocio.TerminoFrecuente;
import bo.aportaya.publicidad.web.SociosController;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S7.M2–M3 · el contrato HTTP de la analitica, las reseñas y las sugerencias del portal: promedio como cadena con un
 * decimal, sin datos del autor; 400 AP-CU150-01, 403 AP-CU150-02, 409 AP-CU141-04, 404 BOLA, 204 al marcar leida,
 * 401 sin sesion y 403 al operador (solo PORTAL_SOCIO). Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class AnaliticaDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000aa");
    static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU150AnaliticaDelSocio cu150;

    @Test
    @DisplayName("analítica: 200 con promedio 4.0 de 2 reseñas, sentimiento y tendencia; rango largo 400 AP-CU150-01")
    void analitica() throws Exception {
        var dos = new CalificacionAgregada(0, 0, 1, 0, 1);
        var a = new Analitica(
                LocalDate.of(2026, 9, 7),
                LocalDate.of(2026, 12, 5),
                dos,
                dos,
                1,
                1,
                0,
                List.of(new PuntoDeTendencia(LocalDate.of(2026, 11, 30), dos, 1, 0)),
                List.of(new TerminoFrecuente("excelente", "POSITIVA", 1)),
                1,
                1,
                CalificacionAgregada.vacia(),
                2);
        when(cu150.ver(eq(SOCIO), isNull(), isNull(), any()))
                .thenReturn(a)
                .thenThrow(new ErrorDeSocio(400, "AP-CU150-01", "rango", java.util.Map.of("campo", "desde")));
        mvc.perform(get("/socios/" + SOCIO + "/analitica").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calificacionSocio.promedio").value("4.0"))
                .andExpect(jsonPath("$.calificacionSocio.cantidad").value(2))
                .andExpect(jsonPath("$.calificacionSocio.distribucion.5").value(1))
                .andExpect(jsonPath("$.sentimiento.positivas").value(1))
                .andExpect(jsonPath("$.tendencia[0].semana").value("2026-11-30"))
                .andExpect(jsonPath("$.terminosFrecuentes[0].termino").value("excelente"))
                .andExpect(jsonPath("$.ventasConfirmadas").value(2));
        mvc.perform(get("/socios/" + SOCIO + "/analitica").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-CU150-01"));
        mvc.perform(get("/socios/" + SOCIO + "/analitica")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/" + SOCIO + "/analitica")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName(
            "reseñas: 200 con el resumen y sin el autor; responder VENTAS 403 AP-CU150-02 y dos veces 409 AP-CU141-04")
    void resenas() throws Exception {
        var r = new Resena(
                UUID.randomUUID(), UUID.randomUUID(), SOCIO, 5, 5, "excelente", false, "PUBLICADA", null, null, AHORA);
        when(cu150.resenas(eq(SOCIO), eq(false), eq(20), isNull(), any()))
                .thenReturn(new CU150AnaliticaDelSocio.PaginaDeResenas(
                        List.of(r), new CalificacionAgregada(0, 0, 0, 0, 1), Optional.empty()));
        mvc.perform(get("/socios/" + SOCIO + "/resenas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumen.promedio").value("5.0"))
                .andExpect(jsonPath("$.items[0].autor").value("Cliente de AportaYa"))
                .andExpect(jsonPath("$.items[0].escritaPor").doesNotExist());
        when(cu150.responder(eq(SOCIO), eq(r.id()), anyString(), anyString(), any()))
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU150-02"))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU141-04", "ya"));
        String[] codigos = {"AP-CU150-02", "AP-CU141-04"};
        int[] estados = {403, 409};
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/socios/" + SOCIO + "/resenas/" + r.id() + "/respuesta")
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"texto\":\"Gracias\"}")
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().is(estados[i]))
                    .andExpect(jsonPath("$.codigo").value(codigos[i]));
        }
    }

    @Test
    @DisplayName("BOLA · las reseñas del portal de un socio que no es del usuario: 404 sin contar por qué")
    void resenasDeUnSocioAjeno() throws Exception {
        UUID ajeno = UUID.randomUUID();
        when(cu150.resenas(eq(ajeno), eq(false), eq(20), isNull(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/" + ajeno + "/resenas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sugerencias: marcar leída 204; de otro socio 404; estado desconocido 400")
    void sugerencias() throws Exception {
        UUID s = UUID.randomUUID();
        mvc.perform(post("/socios/" + SOCIO + "/sugerencias/" + s + "/lectura")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNoContent());
        UUID ajena = UUID.randomUUID();
        doThrow(ErrorDeSocio.noEncontrado()).when(cu150).marcarLeida(eq(SOCIO), eq(ajena), any());
        mvc.perform(post("/socios/" + SOCIO + "/sugerencias/" + ajena + "/lectura")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
        when(cu150.sugerencias(eq(SOCIO), eq("OCULTA"), eq(20), isNull(), any()))
                .thenThrow(new ErrorDeSocio(400, "AP-VAL-01", "estado", java.util.Map.of("campo", "estado")));
        mvc.perform(get("/socios/" + SOCIO + "/sugerencias?estado=OCULTA")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName(
            "reseñas del portal: el socio ajeno (otro socio del portal) recibe 404, igual que un socio inexistente")
    void resenasDeSocioAjeno() throws Exception {
        when(cu150.resenas(eq(SOCIO), eq(false), eq(20), isNull(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/" + SOCIO + "/resenas").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/socios/" + SOCIO + "/resenas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/socios/" + SOCIO + "/resenas").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
    }
}
