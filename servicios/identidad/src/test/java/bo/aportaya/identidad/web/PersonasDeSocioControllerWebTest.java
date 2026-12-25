package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-143 y CU-145 · buscar a la persona, consultar accesos y reenviar: solo {@code SERVICIO_PUBLICIDAD}, sin datos de mas. */
@PruebaWeb(UsuariosDeSocioController.class)
class PersonasDeSocioControllerWebTest {

    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID USUARIO = UUID.fromString("44444444-4444-4444-8444-444444444444");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvitacionesDeSocio invitaciones;

    @MockitoBean
    private PersonasDeSocio personas;

    private static Stream<MockHttpServletRequestBuilder> nuevas() {
        return Stream.of(
                post("/usuarios-de-socio/" + USUARIO + "/reenvio").header("Idempotency-Key", CLAVE),
                post("/usuarios-de-socio/" + USUARIO + "/acceso").header("Idempotency-Key", CLAVE),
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
                null,
                false);
        when(personas.buscar(eq("ana@ejemplo.invalid"), any()))
                .thenReturn(Optional.of(persona))
                .thenReturn(Optional.empty());
        when(personas.consultar(any(), any())).thenReturn(List.of(persona));
        when(invitaciones.reenviar(any(), eq(USUARIO), any())).thenReturn(Optional.empty());
        var pedidos = nuevas().toList();
        var servicio = Sesiones.como("SERVICIO_PUBLICIDAD");
        mvc.perform(pedidos.get(2).with(servicio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoDeAcceso").value("INVITACION_VENCIDA"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("ana@ejemplo"))));
        mvc.perform(pedidos.get(2).with(servicio)).andExpect(status().isNotFound());
        mvc.perform(pedidos.get(3).with(servicio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nivelKyc").value("INTERMEDIO"));
        mvc.perform(pedidos.get(0).with(servicio)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("habilitar por id: 200 con lo que se mandó; quien no existe 404")
    void habilitarAcceso() throws Exception {
        when(invitaciones.habilitar(any(), eq(USUARIO), any()))
                .thenReturn(Optional.of(new InvitacionesDeSocio.Invitado(USUARIO, true, true)))
                .thenReturn(Optional.empty());
        mvc.perform(post("/usuarios-de-socio/" + USUARIO + "/acceso")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitacionEnviada").value(true));
        mvc.perform(post("/usuarios-de-socio/" + USUARIO + "/acceso")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName(
            "reenviar a quien no es usuario de ningún negocio: 404, sin contar si la cuenta existe; sin sesión 401")
    void reenviarAAjeno() throws Exception {
        when(invitaciones.reenviar(any(), eq(USUARIO), any())).thenReturn(Optional.empty());
        mvc.perform(post("/usuarios-de-socio/" + USUARIO + "/reenvio")
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/usuarios-de-socio/" + USUARIO + "/reenvio").header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
    }
}
