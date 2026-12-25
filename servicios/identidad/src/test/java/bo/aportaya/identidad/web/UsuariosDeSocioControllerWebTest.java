package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.socios.aplicacion.InvitacionesDeSocio;
import bo.aportaya.identidad.socios.aplicacion.PersonasDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio;
import bo.aportaya.identidad.socios.dominio.PersonaDeSocio.EstadoDeAcceso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * MKT Ola 2 · CU-145 (lado identidad): el contrato HTTP completo de {@link UsuariosDeSocioController} (L3.H1.M4).
 *
 * <p>Matriz de autorizacion negativa (regla 80.2.3): sin sesion 401; persona (aunque sea ANUNCIANTE), operador con
 * permiso de publicidad, otro servicio y autenticado sin nada → 403 sin tocar el caso de uso. Con
 * {@code SERVICIO_PUBLICIDAD}: 201 con respuesta minima (ni token ni correo), errores del contrato 422
 * AP-CU145-07/08, entrada invalida 400 y revocar 204/404. El caso de uso es un doble declarado: su logica se prueba
 * contra PostgreSQL real en {@code socios/CU145*Test}.
 */
@PruebaWeb(UsuariosDeSocioController.class)
class UsuariosDeSocioControllerWebTest {

    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID USUARIO = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String CUERPO =
            "{\"correo\":\"ana@ejemplo.invalid\",\"nombre\":\"Ana Prueba\",\"socioComercialId\":\"" + SOCIO + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvitacionesDeSocio invitaciones;

    @MockitoBean
    private PersonasDeSocio personas;

    private static MockHttpServletRequestBuilder invitar(String cuerpo) {
        return post("/usuarios-de-socio/invitaciones")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static MockHttpServletRequestBuilder revocar(UUID usuario) {
        return post("/usuarios-de-socio/" + usuario + "/revocacion").header("Idempotency-Key", CLAVE);
    }

    // ---- autorizacion

    @Test
    @DisplayName("sin sesion: invitar y revocar responden 401")
    void sinSesion() throws Exception {
        mvc.perform(invitar(CUERPO)).andExpect(status().isUnauthorized());
        mvc.perform(revocar(USUARIO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(invitaciones);
    }

    @Test
    @DisplayName("una persona ANUNCIANTE del portal no invita ni revoca por la via de servicio: 403 (AP-CU145-06)")
    void personaNo() throws Exception {
        mvc.perform(invitar(CUERPO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        mvc.perform(revocar(USUARIO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(invitaciones);
    }

    @Test
    @DisplayName("un operador con PUBLICIDAD_ANUNCIANTES tampoco: la cuenta del socio la pide el servicio, 403")
    void operadorNo() throws Exception {
        mvc.perform(invitar(CUERPO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(revocar(USUARIO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(invitaciones);
    }

    @Test
    @DisplayName("otro servicio (nucleo-financiero) y un autenticado sin nada: 403")
    void otroServicioNo() throws Exception {
        mvc.perform(invitar(CUERPO).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isForbidden());
        mvc.perform(invitar(CUERPO).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(revocar(USUARIO).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        verifyNoInteractions(invitaciones);
    }

    // ---- invitar

    @Test
    @DisplayName("SERVICIO_PUBLICIDAD invita: 201 con usuarioId, yaExistia e invitacionEnviada; ni token ni correo")
    void invita() throws Exception {
        when(invitaciones.invitar(eq(UUID.fromString(CLAVE)), any(), any()))
                .thenReturn(new InvitacionesDeSocio.Invitado(USUARIO, true, true));

        mvc.perform(invitar(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuarioId").value(USUARIO.toString()))
                .andExpect(jsonPath("$.yaExistia").value(true))
                .andExpect(jsonPath("$.invitacionEnviada").value(true))
                .andExpect(content().string(Matchers.not(Matchers.containsString("ejemplo.invalid"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("token"))));

        verify(invitaciones)
                .invitar(
                        eq(UUID.fromString(CLAVE)),
                        argThat(e -> e.correo().equals("ana@ejemplo.invalid")
                                && e.socioComercialId().equals(SOCIO)),
                        argThat(s -> s.usuarioId().equals(Sesiones.USUARIO)));
    }

    @Test
    @DisplayName("correo de personal interno: 422 AP-CU145-07")
    void personalInterno() throws Exception {
        when(invitaciones.invitar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(145, 7), "Ese correo es del equipo interno."));

        mvc.perform(invitar(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(Matchers.containsString("AP-CU145-07")));
    }

    @Test
    @DisplayName("clave de otra invitacion: 422 AP-CU145-08")
    void claveDeOtra() throws Exception {
        when(invitaciones.invitar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(145, 8), "Esa clave ya se uso."));

        mvc.perform(invitar(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(Matchers.containsString("AP-CU145-08")));
    }

    @Test
    @DisplayName("correo sin cuenta y sin telefono: 422 AP-CU145-09 con el campo que falta")
    void cuentaNuevaPendiente() throws Exception {
        when(invitaciones.invitar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(145, 9), "Faltan datos.", java.util.Map.of("campo", "telefono")));

        mvc.perform(invitar(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU145-09"))
                .andExpect(jsonPath("$.detalle.campo").value("telefono"));
    }

    @Test
    @DisplayName("entrada invalida (sin correo, campo no declarado, sin Idempotency-Key): 400 sin tocar el caso de uso")
    void entradaInvalida() throws Exception {
        mvc.perform(invitar("{\"nombre\":\"Ana\",\"socioComercialId\":\"" + SOCIO + "\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        mvc.perform(invitar("{\"correo\":\"ana@ejemplo.invalid\",\"nombre\":\"Ana\",\"socioComercialId\":\"" + SOCIO
                                + "\",\"rol\":\"ADMIN\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/usuarios-de-socio/invitaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(invitaciones);
    }

    // ---- revocar

    @Test
    @DisplayName("SERVICIO_PUBLICIDAD revoca: 204 (tambien la segunda vez); usuario inexistente 404")
    void revoca() throws Exception {
        UUID inexistente = UUID.fromString("99999999-9999-4999-8999-999999999999");
        when(invitaciones.revocar(eq(USUARIO), any())).thenReturn(true);
        when(invitaciones.revocar(eq(inexistente), any())).thenReturn(false);

        mvc.perform(revocar(USUARIO).with(Sesiones.como("SERVICIO_PUBLICIDAD"))).andExpect(status().isNoContent());
        mvc.perform(revocar(USUARIO).with(Sesiones.como("SERVICIO_PUBLICIDAD"))).andExpect(status().isNoContent());
        mvc.perform(revocar(inexistente).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("revocar con un usuarioId que no es UUID: 400")
    void revocarIdInvalido() throws Exception {
        mvc.perform(post("/usuarios-de-socio/no-es-uuid/revocacion")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(invitaciones);
    }

    // ---- R0-H13: roles internos con sus permisos reales (infra/seeders/minimos/10-roles-y-permisos.json) → 403

    static Stream<Arguments> rolesInternos() {
        return Stream.of(
                Arguments.of("INTERNAL_IDENTITY_ADMIN", new String[] {
                    "USUARIOS_INTERNOS_GESTIONAR", "ROLES_INTERNOS_GESTIONAR", "ACCESOS_ADMINISTRAR"
                }),
                Arguments.of(
                        "ADMIN_PLATAFORMA",
                        new String[] {"ACCESOS_ADMINISTRAR", "USUARIOS_INTERNOS_GESTIONAR", "BACKOFFICE"}),
                Arguments.of("OFICIAL_CUMPLIMIENTO", new String[] {"CUMPLIMIENTO_CASOS", "AUDITORIA_LEER"}),
                Arguments.of("AUDITOR_INTERNO", new String[] {"AUDITORIA_LEER", "BACKOFFICE"}),
                Arguments.of("SUPERVISOR_CUMPLIMIENTO", new String[] {"BLOQUEO_AUTORIDAD_LEVANTAR", "AUDITORIA_LEER"}),
                Arguments.of("ANALISTA_CUMPLIMIENTO", new String[] {"CUMPLIMIENTO_ALERTAS", "CUMPLIMIENTO_EVALUAR"}));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rolesInternos")
    @DisplayName("R0-H13 · un rol interno (aunque administre accesos) no invita ni revoca usuarios de socio: 403")
    void rolInternoNo(String rol, String[] permisos) throws Exception {
        var sesion = Sesiones.como(rol, permisos);
        mvc.perform(invitar(CUERPO).with(sesion)).andExpect(status().isForbidden());
        mvc.perform(revocar(USUARIO).with(sesion)).andExpect(status().isForbidden());
        verifyNoInteractions(invitaciones);
    }

    // ---- E7: reenviar, buscar y consultar

    private static Stream<MockHttpServletRequestBuilder> nuevas() {
        return Stream.of(
                post("/usuarios-de-socio/" + USUARIO + "/reenvio").header("Idempotency-Key", CLAVE),
                post("/usuarios-de-socio/busqueda")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@ejemplo.invalid\"}"),
                post("/usuarios-de-socio/consulta")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioIds\":[\"" + USUARIO + "\"]}"));
    }

    @Test
    @DisplayName("reenviar, buscar y consultar: sin sesion 401; una persona, un operador u otro servicio 403")
    void nuevasSoloParaPublicidad() throws Exception {
        for (var p : nuevas().toList()) {
            mvc.perform(p).andExpect(status().isUnauthorized());
        }
        for (var sesion : List.of(
                Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"),
                Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES"),
                Sesiones.como("SERVICIO_NUCLEO_FINANCIERO"))) {
            for (var p : nuevas().toList()) {
                mvc.perform(p.with(sesion)).andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(invitaciones, personas);
    }

    @Test
    @DisplayName(
            "la persona sale con el correo enmascarado y su estado; 404 si nadie lo tiene o no es usuario de un socio")
    void personaEnmascarada() throws Exception {
        var persona = new PersonaDeSocio(
                USUARIO,
                "Ana",
                "Prueba",
                "a***@ejemplo.invalid",
                "INTERMEDIO",
                EstadoDeAcceso.INVITACION_VENCIDA,
                null);
        when(personas.buscar(eq("ana@ejemplo.invalid"), any()))
                .thenReturn(Optional.of(persona))
                .thenReturn(Optional.empty());
        when(personas.consultar(any(), any())).thenReturn(List.of(persona));
        when(invitaciones.reenviar(any(), eq(USUARIO), any())).thenReturn(Optional.empty());
        var pedidos = nuevas().toList();
        var servicio = Sesiones.como("SERVICIO_PUBLICIDAD");
        mvc.perform(pedidos.get(1).with(servicio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoDeAcceso").value("INVITACION_VENCIDA"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("ana@ejemplo"))));
        mvc.perform(pedidos.get(1).with(servicio)).andExpect(status().isNotFound());
        mvc.perform(pedidos.get(2).with(servicio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nivelKyc").value("INTERMEDIO"));
        mvc.perform(pedidos.get(0).with(servicio)).andExpect(status().isNotFound());
    }
}
