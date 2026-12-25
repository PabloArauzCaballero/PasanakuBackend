package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio.Usuario;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CambiarAccesoDelUsuario;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.EstadoDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import bo.aportaya.publicidad.web.SociosController;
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
 * H2.S3.M4–M5 · el contrato HTTP de los usuarios del socio, mis socios y {@code consultarRepresentacion}: la matriz
 * negativa (401, 403 sin permiso, 404 BOLA, 403 AP-CU145-03, 409 AP-CU145-02/04, 503 AP-CU145-05) y la respuesta
 * minima (sin correo). {@code consultarRepresentacion} es SOLO del servicio nucleo-financiero. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class UsuariosDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000b1");
    static final UUID REP = UUID.fromString("5a000000-0000-4000-8000-0000000000b2");
    static final String INVITACION = "{\"correo\":\"p@ejemplo.bo\",\"nombre\":\"Persona Prueba\",\"rol\":\"VENTAS\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU145UsuariosDelSocio cu145;

    @MockitoBean
    private CambiarAccesoDelUsuario cambios;

    static VinculoDelSocio vinculo(String rol, String estado) {
        return new VinculoDelSocio(
                REP,
                SOCIO,
                UUID.randomUUID(),
                rol,
                estado,
                OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC),
                AccesoDelSocio.de(RolDelSocio.valueOf(rol)),
                2);
    }

    static Usuario usuario(String rol, String estado) {
        return new Usuario(
                vinculo(rol, estado),
                Optional.of(new Persona(
                        UUID.randomUUID(),
                        "Persona",
                        "Prueba",
                        "p***@ejemplo.bo",
                        "NINGUNO",
                        EstadoDeAcceso.INVITACION_PENDIENTE,
                        null,
                        false)),
                Optional.of(true),
                false);
    }

    @Test
    @DisplayName("invitar: 201 con nombre de pila e inicial y sin el correo; 403-03, 409-02 y 503-05 con su código")
    void invitar() throws Exception {
        when(cu145.invitar(eq(SOCIO), any(), any(), anyString(), any(), eq(false)))
                .thenReturn(usuario("VENTAS", "ACTIVO"))
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU145-03"))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU145-02", "no lista"))
                .thenThrow(ErrorDeSocio.noDisponible("AP-CU145-05", "caida"));
        int[] estados = {201, 403, 409, 503};
        String[] codigos = {null, "AP-CU145-03", "AP-CU145-02", "AP-CU145-05"};
        for (int i = 0; i < estados.length; i++) {
            var r = mvc.perform(post("/socios/" + SOCIO + "/usuarios")
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(INVITACION)
                            .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                    .andExpect(status().is(estados[i]));
            if (codigos[i] == null) {
                r.andExpect(jsonPath("$.nombre").value("Persona P."))
                        .andExpect(jsonPath("$.correo").doesNotExist());
            } else {
                r.andExpect(jsonPath("$.codigo").value(codigos[i]));
            }
        }
    }

    @Test
    @DisplayName("invitar sin sesión 401, sin permiso 403 y con un rol desconocido 400, sin llegar al caso de uso")
    void invitarNegativos() throws Exception {
        mvc.perform(post("/socios/" + SOCIO + "/usuarios")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVITACION))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/socios/" + SOCIO + "/usuarios")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVITACION)
                        .with(Sesiones.como("PARTICIPANTE", "GRUPOS_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/socios/" + SOCIO + "/usuarios")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INVITACION.replace("VENTAS", "DUENO"))
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu145);
    }

    @Test
    @DisplayName("listar 200; de otro socio 404; cambiar rol del último ADMIN 409 AP-CU145-04; revocar 200 REVOCADO")
    void listarCambiarRevocar() throws Exception {
        when(cu145.listar(eq(SOCIO), any(), eq(false), any())).thenReturn(List.of(usuario("ADMIN", "ACTIVO")));
        mvc.perform(get("/socios/" + SOCIO + "/usuarios").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].rol").value("ADMIN"));
        UUID otro = UUID.randomUUID();
        when(cu145.listar(eq(otro), any(), eq(false), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/" + otro + "/usuarios").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotFound());
        when(cambios.editar(eq(SOCIO), eq(REP), any(), eq(2), any(), eq(false)))
                .thenThrow(ErrorDeSocio.conflicto("AP-CU145-04", "ultimo"));
        mvc.perform(patch("/socios/" + SOCIO + "/usuarios/" + REP)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"VENTAS\",\"version\":2}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU145-04"));
        // E7: sin la version leida no se edita (la ultima persona no pisa a la otra en silencio).
        mvc.perform(patch("/socios/" + SOCIO + "/usuarios/" + REP)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"VENTAS\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
        when(cambios.revocar(eq(SOCIO), eq(REP), anyString(), any(), eq(false)))
                .thenReturn(usuario("VENTAS", "REVOCADO"));
        mvc.perform(post("/socios/" + SOCIO + "/usuarios/" + REP + "/revocacion")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("REVOCADO"));
    }

    @Test
    @DisplayName("mis socios: 200 con el rol; el operador sin PORTAL_SOCIO 403")
    void misSocios() throws Exception {
        when(cu145.misSocios(any()))
                .thenReturn(List.of(new MiSocio(
                        SOCIO, "Comercio de prueba", null, "ACTIVO", AccesoDelSocio.de(RolDelSocio.VENTAS))));
        mvc.perform(get("/socios/mios").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].rol").value("VENTAS"))
                .andExpect(jsonPath("$.items[0].plantilla").value("VENTAS"))
                .andExpect(jsonPath("$.items[0].permisos").isArray());
        mvc.perform(get("/socios/mios").with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "consultarRepresentacion: 200 solo para SERVICIO_NUCLEO_FINANCIERO; portal u operador 403; sin vínculo 404")
    void representacion() throws Exception {
        UUID usuario = UUID.randomUUID();
        String ruta = "/socios/interno/" + SOCIO + "/representantes/" + usuario;
        when(cu145.representacion(eq(SOCIO), eq(usuario), any()))
                .thenReturn(new CU145UsuariosDelSocio.Representacion(
                        SOCIO, usuario, "ADMIN", java.util.Set.of(), true, java.util.List.of(), "ACTIVO", false))
                .thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get(ruta).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN"))
                .andExpect(jsonPath("$.estadoSocio").value("ACTIVO"))
                // nucleo-financiero rechaza un campo que no conoce: esta respuesta no crece (E7).
                .andExpect(jsonPath("$.length()").value(4));
        mvc.perform(get(ruta).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isNotFound());
        mvc.perform(get(ruta).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isForbidden());
        mvc.perform(get(ruta).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName(
            "consultarPermisosDeDinero: distingue retirar de cambiar la cuenta; solo para SERVICIO_NUCLEO_FINANCIERO; sin vínculo 404")
    void permisosDeDinero() throws Exception {
        UUID usuario = UUID.randomUUID();
        String ruta = "/socios/interno/" + SOCIO + "/usuarios/" + usuario + "/permisos-de-dinero";
        when(cu145.representacion(eq(SOCIO), eq(usuario), any()))
                .thenReturn(new CU145UsuariosDelSocio.Representacion(
                        SOCIO,
                        usuario,
                        "VENTAS",
                        java.util.Set.of(
                                bo.aportaya.publicidad.socios.dominio.PermisoDelSocio.BILLETERA_VER,
                                bo.aportaya.publicidad.socios.dominio.PermisoDelSocio.BILLETERA_RETIRAR),
                        true,
                        java.util.List.of(SOCIO),
                        "ACTIVO",
                        true))
                .thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get(ruta).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frenado").value(true))
                .andExpect(jsonPath("$.permisos[0]").value("BILLETERA_VER"))
                .andExpect(jsonPath("$.permisos[1]").value("BILLETERA_RETIRAR"))
                .andExpect(jsonPath("$.permisos.length()").value(2))
                .andExpect(jsonPath("$.todasLasSucursales").value(true))
                .andExpect(jsonPath("$.sucursalesPermitidas[0]").value(SOCIO.toString()));
        mvc.perform(get(ruta).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isNotFound());
        mvc.perform(get(ruta).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isForbidden());
        mvc.perform(get(ruta).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
    }
}
