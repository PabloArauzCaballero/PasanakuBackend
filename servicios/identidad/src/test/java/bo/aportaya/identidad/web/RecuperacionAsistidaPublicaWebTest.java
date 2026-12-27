package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda;
import bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.aplicacion.RecuperacionesDeAcceso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-09 §4b · las rutas de quien perdio el telefono, sin sesion, y el freno de la duena, con la suya. */
@PruebaWeb(CuentaController.class)
@Import(CookieDeRefresco.class)
@MockitoBean(
        types = {
            InvitacionesDeCuenta.class,
            RecuperacionesDeAcceso.class,
            CambiarClaveDeCuenta.class,
            CU09PedirClaveOlvidada.class,
            CU09ConfirmarClaveOlvidada.class
        })
class RecuperacionAsistidaPublicaWebTest {

    private static final String ID = "c0900000-0000-4000-8000-0000000000b1";
    private static final String CREDENCIAL = "Credencial-De-Recuperacion";
    private static final String MIA = "a".repeat(64);
    private static final String AJENA = "b".repeat(64);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU09RecuperarConAyuda ayuda;

    @MockitoBean
    private CU09FrenarRecuperacionAsistida freno;

    @Test
    @DisplayName("correcto: pedir y confirmar el correo no piden sesion ni se cachean")
    void sinSesion() throws Exception {
        when(ayuda.solicitar(any(), any())).thenReturn(new CU09PedirClaveOlvidada.Recibido(900, 120));
        when(ayuda.confirmarCorreo(any(), eq("12345678"), any())).thenReturn(Optional.of(MIA));
        mvc.perform(post("/cuenta/recuperacion-asistida")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pedidoId\":\"" + ID + "\",\"telefonoE164\":\"+59170000001\","
                                + "\"correoNuevo\":\"alguien@ejemplo.test\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(post("/cuenta/recuperacion-asistida/{id}/correo", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.credencial").value(MIA));
    }

    @Test
    @DisplayName("invalido: ni telefono ni correo es 400; un codigo errado es 422 AP-CU09-04")
    void entradaInvalida() throws Exception {
        mvc.perform(post("/cuenta/recuperacion-asistida")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pedidoId\":\"" + ID + "\",\"correoNuevo\":\"alguien@ejemplo.test\"}"))
                .andExpect(status().isBadRequest());
        when(ayuda.confirmarCorreo(any(), any(), any())).thenReturn(Optional.empty());
        // El codigo del pedido de otra persona es un codigo ajeno: el mismo rechazo.
        mvc.perform(post("/cuenta/recuperacion-asistida/{id}/correo", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"00000000\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU09-04"));
    }

    @Test
    @DisplayName("invalido: la credencial ajena no ve, no manda ni recibe nada; sin credencial es 400")
    void credencialAjena() throws Exception {
        var rechazo = new ErrorDeNegocio(CodigoError.de(9, 15), "Ese pedido ya no sirve. Empeza uno nuevo.");
        when(ayuda.consultar(any(), eq(AJENA), any())).thenThrow(rechazo);
        when(ayuda.enviar(any(), eq(AJENA), any())).thenThrow(rechazo);
        when(ayuda.pedirCodigoFinal(any(), eq(AJENA), any())).thenThrow(rechazo);
        when(ayuda.subirFoto(any(), eq(AJENA), any(), any(), any())).thenThrow(rechazo);
        var foto = new MockMultipartFile("archivo", "f.jpg", "image/jpeg", new byte[] {1});
        mvc.perform(get("/cuenta/recuperacion-asistida/{id}", ID).header(CREDENCIAL, AJENA))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/cuenta/recuperacion-asistida/{id}/envio", ID).header(CREDENCIAL, AJENA))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/cuenta/recuperacion-asistida/{id}/codigo", ID).header(CREDENCIAL, AJENA))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/cuenta/recuperacion-asistida/{id}/fotos", ID)
                        .file(foto)
                        .param("cara", "SELFIE")
                        .header(CREDENCIAL, AJENA))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/cuenta/recuperacion-asistida/{id}", ID)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("correcto: con la credencial propia se manda la foto y se ve el estado")
    void conLaPropia() throws Exception {
        when(ayuda.subirFoto(any(), eq(MIA), eq("SELFIE"), any(), any()))
                .thenReturn(new CU09RecuperarConAyuda.Estado("FOTOS_PENDIENTES", Set.of("SELFIE"), null, null, null));
        mvc.perform(multipart("/cuenta/recuperacion-asistida/{id}/fotos", ID)
                        .file(new MockMultipartFile("archivo", "f.jpg", "image/jpeg", new byte[] {1}))
                        .param("cara", "SELFIE")
                        .header(CREDENCIAL, MIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotos[0]").value("SELFIE"));
    }

    @Test
    @DisplayName("correcto e invalido: solo la persona con su sesion ve la espera y la frena")
    void elFreno() throws Exception {
        mvc.perform(post("/cuenta/recuperacion-asistida/freno")).andExpect(status().isUnauthorized());
        mvc.perform(get("/cuenta/recuperacion-asistida/en-espera")).andExpect(status().isUnauthorized());
        mvc.perform(post("/cuenta/recuperacion-asistida/freno").with(Sesiones.como("SOPORTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(freno);
        when(freno.frenar(any()))
                .thenReturn(new bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida.Freno(
                        1, true, java.time.OffsetDateTime.parse("2027-01-01T10:00:00Z")));
        when(freno.enEspera(any())).thenReturn(Optional.empty());
        mvc.perform(post("/cuenta/recuperacion-asistida/freno").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frenadas").value(1))
                .andExpect(jsonPath("$.pasoAlEquipo").value(true))
                .andExpect(jsonPath("$.resuelvenAntesDe").exists());
        mvc.perform(get("/cuenta/recuperacion-asistida/en-espera").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk());
    }
}
