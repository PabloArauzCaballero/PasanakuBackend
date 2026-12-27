package bo.aportaya.notificaciones.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush;
import bo.aportaya.notificaciones.aplicacion.GestionarCanalPush.CanalRegistrado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * El contrato de {@code PUT/DELETE /notificaciones/canal-push} por la guardia real: quien llama (401/403), lo que se
 * acepta (lista blanca de campos, plataforma codificada, token en el CUERPO) y lo que NO sale (el token). El caso de
 * uso va con doble: lo que hace con la base lo prueba {@code CU80CanalPushTest} contra PostgreSQL real.
 */
@PruebaWeb(NotificacionesController.class)
class CanalPushWebTest {

    // Sintetico: no es el token de ningun aparato.
    private static final String TOKEN = String.join("-", "sintetico", "dispositivo", "de", "prueba", "uno");
    private static final String CUERPO = "{\"token\":\"" + TOKEN + "\",\"plataforma\":\"ANDROID\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.RevisarPlantillas revisarPlantillas;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria estadoDeLaMensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria altaDeProveedor;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores operacionDeProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GobernarProveedores gobernarProveedores;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.VigilarAlarmas vigilarAlarmas;

    @MockitoBean
    private GestionarCanalPush canalPush;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.SolicitarAviso avisos;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarSupresion supresiones;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta cu82;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.ConsultarMensajeria mensajeria;

    @MockitoBean
    private bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos avisosInternos;

    private ResultActions registrar(
            org.springframework.test.web.servlet.request.RequestPostProcessor sesion, String cuerpo) throws Exception {
        var peticion = put("/notificaciones/canal-push")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    @Test
    @DisplayName("correcto: el participante registra su token, la persona sale de la SESION y el token no vuelve")
    void registra() throws Exception {
        UUID canal = UUID.randomUUID();
        when(canalPush.registrar(any(), any(), any())).thenReturn(new CanalRegistrado(canal, "ANDROID"));

        var respuesta = registrar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), CUERPO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(canal.toString()))
                .andExpect(jsonPath("$.plataforma").value("ANDROID"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andReturn();

        ArgumentCaptor<ContextoSesion> contexto = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(canalPush).registrar(eq(TOKEN), eq("ANDROID"), contexto.capture());
        assertThat(contexto.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
        assertThat(respuesta.getResponse().getContentAsString()).doesNotContain(TOKEN);
        assertThat(respuesta.getRequest().getRequestURI()).doesNotContain(TOKEN);
    }

    @Test
    @DisplayName("correcto: la baja contesta 204 y es de la persona de la sesion")
    void baja() throws Exception {
        mvc.perform(delete("/notificaciones/canal-push").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNoContent());
        ArgumentCaptor<ContextoSesion> contexto = ArgumentCaptor.forClass(ContextoSesion.class);
        verify(canalPush).darDeBaja(contexto.capture());
        assertThat(contexto.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
    }

    @Test
    @DisplayName("rechaza: sin token es 401 y el caso de uso no se entera (alta y baja)")
    void sinToken() throws Exception {
        registrar(null, CUERPO).andExpect(status().isUnauthorized());
        mvc.perform(delete("/notificaciones/canal-push")).andExpect(status().isUnauthorized());
        verifyNoInteractions(canalPush);
    }

    @Test
    @DisplayName("rechaza: un rol sin PARTICIPANTE (soporte, servicio) es 403 en alta y baja")
    void rolInsuficiente() throws Exception {
        registrar(Sesiones.como("SOPORTE", "SOPORTE"), CUERPO).andExpect(status().isForbidden());
        registrar(Sesiones.como("SERVICIO_ENTREGAS", "ENTREGA_EJECUTAR"), CUERPO)
                .andExpect(status().isForbidden());
        mvc.perform(delete("/notificaciones/canal-push").with(Sesiones.como("SOPORTE", "SOPORTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(canalPush);
    }

    @Test
    @DisplayName("rechaza: un usuarioId en el cuerpo es 400 (lista blanca): nadie registra a nombre de otro")
    void usuarioEnElCuerpo() throws Exception {
        registrar(
                        Sesiones.como("PARTICIPANTE", "PARTICIPANTE"),
                        "{\"token\":\"" + TOKEN + "\",\"plataforma\":\"ANDROID\",\"usuarioId\":\""
                                + Sesiones.OTRO_USUARIO + "\"}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(canalPush);
    }

    @Test
    @DisplayName("rechaza: plataforma fuera del catalogo (WEB) o ausente es 400")
    void plataformaInvalida() throws Exception {
        var sesion = Sesiones.como("PARTICIPANTE", "PARTICIPANTE");
        registrar(sesion, "{\"token\":\"" + TOKEN + "\",\"plataforma\":\"WEB\"}")
                .andExpect(status().isBadRequest());
        registrar(sesion, "{\"token\":\"" + TOKEN + "\"}").andExpect(status().isBadRequest());
        verifyNoInteractions(canalPush);
    }

    @Test
    @DisplayName(
            "limite: el token de 20 y de 255 caracteres entra; el de 19, el de 256 y el que trae caracteres raros no")
    void limitesDelToken() throws Exception {
        var sesion = Sesiones.como("PARTICIPANTE", "PARTICIPANTE");
        when(canalPush.registrar(any(), any(), any())).thenReturn(new CanalRegistrado(UUID.randomUUID(), "IOS"));
        registrar(sesion, cuerpoCon("a".repeat(20))).andExpect(status().isOk());
        registrar(sesion, cuerpoCon("a".repeat(255))).andExpect(status().isOk());
        registrar(sesion, cuerpoCon("a".repeat(19))).andExpect(status().isBadRequest());
        registrar(sesion, cuerpoCon("a".repeat(256))).andExpect(status().isBadRequest());
        registrar(sesion, cuerpoCon("a".repeat(30) + "/../etc")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("invalido: un rechazo del caso de uso sale con el codigo del contrato (422) y SIN el token")
    void reglaDeNegocio() throws Exception {
        when(canalPush.registrar(any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(80, 7), "Pediste no recibir avisos en este dispositivo."));

        var respuesta = registrar(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"), CUERPO)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU80-07"))
                .andReturn();
        assertThat(respuesta.getResponse().getContentAsString()).doesNotContain(TOKEN);
    }

    private static String cuerpoCon(String token) {
        return "{\"token\":\"" + token + "\",\"plataforma\":\"IOS\"}";
    }
}
