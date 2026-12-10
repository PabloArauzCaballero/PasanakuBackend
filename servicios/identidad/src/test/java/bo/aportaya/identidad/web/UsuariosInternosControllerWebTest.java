package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos;
import bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoDetalle;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@PruebaWeb(UsuariosInternosController.class)
// CU-08 por asignacion (GU-B): las rutas de accesos viven en el mismo controlador.
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.class,
            bo.aportaya.identidad.aplicacion.CU08DarDeBaja.class,
            bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos.class,
            bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos.class
        })
class UsuariosInternosControllerWebTest {

    private static final UUID USUARIO_ID = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID PERFIL_ID = UUID.fromString("22222222-3333-4444-5555-666666666666");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GestionarUsuariosInternos casoDeUso;

    @MockitoBean
    private ListarUsuariosInternos listado;

    @MockitoBean
    private ResolverNombresDeUsuariosInternos nombres;

    @Test
    @DisplayName("listar: 200 con lista de usuarios internos")
    void listarUsuariosInternosOk() throws Exception {
        UsuarioInternoResumen u = new UsuarioInternoResumen();
        u.setId(PERFIL_ID);
        u.setUsuarioId(USUARIO_ID);
        u.setNombres("Carlos");
        u.setApellidos("Mamani");
        u.setCorreo("carlos.mamani@aportaya.bo");
        u.setDepartamento("RIESGOS");
        u.setCargo("Analista de Riesgo");
        u.setEstado("ACTIVO");

        when(listado.listar(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(u));

        mvc.perform(get("/usuarios-internos").with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(PERFIL_ID.toString()))
                .andExpect(jsonPath("$[0].correo").value("carlos.mamani@aportaya.bo"))
                .andExpect(jsonPath("$[0].departamento").value("RIESGOS"));
    }

    @Test
    @DisplayName("consultar: 200 con detalle completo de usuario interno")
    void consultarUsuarioInternoOk() throws Exception {
        UsuarioInternoDetalle d = new UsuarioInternoDetalle();
        d.setId(PERFIL_ID);
        d.setUsuarioId(USUARIO_ID);
        d.setNombres("Carlos");
        d.setApellidos("Mamani");
        d.setCorreo("carlos.mamani@aportaya.bo");
        d.setDepartamento("RIESGOS");
        d.setCargo("Analista de Riesgo");
        d.setEstado("ACTIVO");
        d.setRoles(List.of("RISK_ANALYST"));
        d.setPermisosEfectivos(List.of("ALERTAS_RIESGO_LEER", "SCORE_CONSULTAR"));

        when(casoDeUso.consultar(any(), any())).thenReturn(Optional.of(d));

        mvc.perform(get("/usuarios-internos/{id}", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PERFIL_ID.toString()))
                .andExpect(jsonPath("$.roles[0]").value("RISK_ANALYST"))
                .andExpect(jsonPath("$.permisosEfectivos[0]").value("ALERTAS_RIESGO_LEER"));
    }

    @Test
    @DisplayName("consultar: 404 si el usuario interno no existe")
    void consultarUsuarioInternoNotFound() throws Exception {
        when(casoDeUso.consultar(any(), any())).thenReturn(Optional.empty());

        mvc.perform(get("/usuarios-internos/{id}", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_LEER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("crear: 201 con Idempotency-Key y datos válidos")
    void crearUsuarioInternoOk() throws Exception {
        UsuarioInternoDetalle creado = new UsuarioInternoDetalle();
        creado.setId(PERFIL_ID);
        creado.setUsuarioId(USUARIO_ID);
        creado.setCorreo("nuevo.operador@aportaya.bo");
        creado.setDepartamento("OPERACIONES");

        when(casoDeUso.crear(any(EntradaAltaUsuarioInterno.class), any())).thenReturn(creado);

        String json =
                """
                {
                  "telefono": "+59178901234",
                  "fechaNacimiento": "1988-03-21",
                  "nombres": "Laura",
                  "apellidos": "Rojas",
                  "correo": "nuevo.operador@aportaya.bo",
                  "departamento": "OPERACIONES",
                  "cargo": "Especialista de Conciliacion",
                  "rolCodigo": "OPERATIONS_ANALYST"
                }
                """;

        mvc.perform(post("/usuarios-internos")
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(PERFIL_ID.toString()))
                .andExpect(jsonPath("$.correo").value("nuevo.operador@aportaya.bo"));
    }

    @Test
    @DisplayName("crear: 400 si falta la fecha de nacimiento, sin valor por omision (GU-17)")
    void crearSinFechaDeNacimiento() throws Exception {
        String json =
                """
                {
                  "telefono": "+59178901234",
                  "nombres": "Laura",
                  "apellidos": "Rojas",
                  "correo": "nuevo.operador@aportaya.bo",
                  "departamento": "OPERACIONES",
                  "cargo": "Especialista de Conciliacion",
                  "rolCodigo": "OPERATIONS_ANALYST"
                }
                """;

        mvc.perform(post("/usuarios-internos")
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("actualizar: 200 al modificar departamento, cargo o estado con motivo")
    void actualizarUsuarioInternoOk() throws Exception {
        UsuarioInternoDetalle modificado = new UsuarioInternoDetalle();
        modificado.setId(PERFIL_ID);
        modificado.setCargo("Líder de Riesgo");

        when(casoDeUso.esInterno(any(), any())).thenReturn(true);
        when(casoDeUso.actualizar(any(), any(EntradaActualizarUsuarioInterno.class), any()))
                .thenReturn(modificado);

        String json =
                """
                {
                  "cargo": "Líder de Riesgo",
                  "motivo": "Promocion interna aprobada en comite"
                }
                """;

        mvc.perform(patch("/usuarios-internos/{id}", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cargo").value("Líder de Riesgo"));
    }

    @Test
    @DisplayName(
            "asignarRoles (PUT deprecado, R2-01): 410 AP-CU08-16 sin efecto aun con el permiso: cambiaba roles sin step-up")
    void asignarRolesRetirada() throws Exception {
        String json =
                """
                {
                  "roles": ["RISK_ANALYST", "FRAUD_ANALYST"],
                  "motivo": "Asignacion de funciones de monitoreo antifraude"
                }
                """;

        for (String permiso : List.of("USUARIOS_INTERNOS_GESTIONAR", "ACCESOS_ADMINISTRAR")) {
            mvc.perform(put("/usuarios-internos/{id}/roles", PERFIL_ID)
                            .with(Sesiones.como("SISTEMAS_ADMIN", permiso))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU08-16"));
        }
        verifyNoInteractions(casoDeUso);
    }

    @Test
    @DisplayName("asignarRoles (PUT deprecado): sin el permiso responde 403, no 410: no le cuenta a nadie que existio")
    void asignarRolesSinPermiso() throws Exception {
        mvc.perform(put("/usuarios-internos/{id}/roles", PERFIL_ID)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"X\"],\"motivo\":\"motivo valido\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/usuarios-internos/{id}/roles", PERFIL_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"X\"],\"motivo\":\"motivo valido\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(casoDeUso);
    }

    @Test
    @DisplayName("F1.L4.M10 · actualizar: el id de un participante (no es personal interno) responde 404 y no llega al caso de uso")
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

    @Test
    @DisplayName("desbloquear: 200 con motivo formal")
    void desbloquearOk() throws Exception {
        UsuarioInternoDetalle desbloqueado = new UsuarioInternoDetalle();
        desbloqueado.setId(PERFIL_ID);
        desbloqueado.setBloqueadoHasta(null);

        when(casoDeUso.esInterno(any(), any())).thenReturn(true);
        when(casoDeUso.desbloquear(any(), any(), any(), any())).thenReturn(desbloqueado);

        String json =
                """
                {
                  "motivo": "Verificacion de identidad por canal seguro completada"
                }
                """;

        mvc.perform(post("/usuarios-internos/{id}/desbloquear", PERFIL_ID)
                        .with(Sesiones.como("SISTEMAS_ADMIN", "USUARIOS_INTERNOS_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("seguridad: 401 si no hay sesion autenticada")
    void sinSesionRechaza401() throws Exception {
        mvc.perform(get("/usuarios-internos")).andExpect(status().isUnauthorized());
        verifyNoInteractions(casoDeUso);
    }

    @Test
    @DisplayName("seguridad: 403 si el rol no tiene el permiso necesario")
    void rolInsuficienteRechaza403() throws Exception {
        mvc.perform(get("/usuarios-internos").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/usuarios-internos")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(casoDeUso);
    }
}
