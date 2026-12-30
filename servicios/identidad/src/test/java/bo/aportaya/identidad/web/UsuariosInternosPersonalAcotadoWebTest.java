package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** F1.L4.M10 · la ruta {@code /usuarios-internos} es solo del personal interno: el id de un participante es 404. */
@PruebaWeb(UsuariosInternosController.class)
// CU-08 por asignacion (GU-B): las rutas de accesos viven en el mismo controlador.
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.class,
            bo.aportaya.identidad.aplicacion.CU08DarDeBaja.class,
            bo.aportaya.identidad.aplicacion.CU08RevisarAccesos.class,
            bo.aportaya.identidad.aplicacion.SolicitudesDeFicha.class,
            bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos.class,
            bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos.class
        })
class UsuariosInternosPersonalAcotadoWebTest {

    private static final UUID PERFIL_ID = UUID.fromString("22222222-3333-4444-5555-666666666666");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador invitacionDeOperador;

    @MockitoBean
    private GestionarUsuariosInternos casoDeUso;

    @MockitoBean
    private ListarUsuariosInternos listado;

    @MockitoBean
    private ResolverNombresDeUsuariosInternos nombres;

    @Test
    @DisplayName(
            "F1.L4.M10 · actualizar: el id de un participante (no es personal interno) responde 404 y no llega al caso de uso")
    void actualizarUnParticipanteEs404() throws Exception {
        when(casoDeUso.esInterno(any(), any())).thenReturn(false);

        mvc.perform(patch("/usuarios-internos/{id}", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"ACTIVO\",\"motivo\":\"Activar a un participante saltando el KYC\"}"))
                .andExpect(status().isNotFound());
        org.mockito.Mockito.verify(casoDeUso, org.mockito.Mockito.never()).actualizar(any(), any(), any());
    }

    @Test
    @DisplayName("F1.L4.M10 · desbloquear: el id de un participante responde 404")
    void desbloquearUnParticipanteEs404() throws Exception {
        when(casoDeUso.esInterno(any(), any())).thenReturn(false);

        mvc.perform(post("/usuarios-internos/{id}/desbloquear", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Verificacion de identidad por canal seguro completada\"}"))
                .andExpect(status().isNotFound());
        org.mockito.Mockito.verify(casoDeUso, org.mockito.Mockito.never()).desbloquear(any(), any(), any(), any());
    }

    @Test
    @DisplayName("F1.L4.M10 · actualizar: sin permiso 403 y sin token 401, sin tocar el caso de uso")
    void actualizarSinPermisoNiToken() throws Exception {
        String cuerpo = "{\"cargo\":\"Analista\",\"motivo\":\"Cambio de cargo aprobado\"}";
        mvc.perform(patch("/usuarios-internos/{id}", PERFIL_ID)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/usuarios-internos/{id}", PERFIL_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(casoDeUso);
    }
}
