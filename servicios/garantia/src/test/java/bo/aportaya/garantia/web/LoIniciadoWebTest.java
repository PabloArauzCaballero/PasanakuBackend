package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.dominio.GestionYaIniciada;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Condicion 185 · leer y cancelar lo iniciado: solo quien administra el grupo, y sin personas ni importes. */
@PruebaWeb(GarantiaController.class)
class LoIniciadoWebTest {

    private static final UUID GRUPO = UUID.fromString("b3100000-0000-4000-8000-000000000001");
    private static final UUID REEMPLAZO = UUID.fromString("b3100000-0000-4000-8000-000000000002");
    private static final UUID DISOLUCION = UUID.fromString("b3100000-0000-4000-8000-000000000003");
    private static final OffsetDateTime FECHA = OffsetDateTime.parse("2026-12-20T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private CU67DisolverConCifrasDeSusDuenos cu67ConCifras;

    @Test
    @DisplayName("quien administra ve lo iniciado, si se puede cancelar y que hoy esta apagado")
    void lee() throws Exception {
        when(cu66.delGrupo(eq(GRUPO), any())).thenReturn(List.of(new GestionYaIniciada(REEMPLAZO, "EJECUTADO", FECHA)));
        when(cu67.delGrupo(eq(GRUPO), any()))
                .thenReturn(Optional.of(new GestionYaIniciada(DISOLUCION, "CALCULADA", FECHA)));

        mvc.perform(get("/garantia/grupos/{id}/reemplazo-y-disolucion", GRUPO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.habilitado").value(false))
                .andExpect(jsonPath("$.iniciados[0].tipo").value("DISOLUCION"))
                .andExpect(jsonPath("$.iniciados[0].sePuedeCancelar").value(true))
                .andExpect(jsonPath("$.iniciados[1].id").value(REEMPLAZO.toString()))
                .andExpect(jsonPath("$.iniciados[1].sePuedeCancelar").value(false));
    }

    @Test
    @DisplayName("quien administra cancela un reemplazo y una disolucion")
    void cancela() throws Exception {
        when(cu66.cancelar(eq(REEMPLAZO), any())).thenReturn("FALLIDO");
        when(cu67.cancelar(eq(DISOLUCION), any())).thenReturn("CANCELADA");

        mvc.perform(post("/garantia/reemplazos/{id}/cancelacion", REEMPLAZO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("FALLIDO"));
        mvc.perform(post("/garantia/disoluciones/{id}/cancelacion", DISOLUCION)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"));
    }

    @Test
    @DisplayName("rechaza a quien administra otro grupo: 404 y no se lee ni se cancela nada")
    void deOtroGrupo() throws Exception {
        doThrow(new AdministradorDelGrupo.NoEsDelGrupo(66)).when(administrador).exigirDelReemplazo(any(), any());
        doThrow(new AdministradorDelGrupo.NoEsDelGrupo(67)).when(administrador).exigirDeLaDisolucion(any(), any());
        doThrow(new AdministradorDelGrupo.NoEsDelGrupo(67)).when(administrador).exigirDelGrupo(any(), eq(67), any());

        mvc.perform(post("/garantia/reemplazos/{id}/cancelacion", REEMPLAZO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/garantia/disoluciones/{id}/cancelacion", DISOLUCION)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/garantia/grupos/{id}/reemplazo-y-disolucion", GRUPO)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isNotFound());

        verify(cu66, never()).cancelar(any(), any());
        verify(cu67, never()).cancelar(any(), any());
        verify(cu66, never()).delGrupo(any(), any());
    }

    @Test
    @DisplayName("rechaza a un participante sin permiso de administrar (403) y a quien no inicio sesion (401)")
    void sinPermiso() throws Exception {
        mvc.perform(post("/garantia/disoluciones/{id}/cancelacion", DISOLUCION).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/garantia/grupos/{id}/reemplazo-y-disolucion", GRUPO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/garantia/reemplazos/{id}/cancelacion", REEMPLAZO)).andExpect(status().isUnauthorized());
        verify(cu67, never()).cancelar(any(), any());
    }
}
