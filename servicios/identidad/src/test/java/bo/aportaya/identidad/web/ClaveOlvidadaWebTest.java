package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU09ConfirmarClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.aplicacion.RecuperacionesDeAcceso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El contrato HTTP de {@code /cuenta/clave-olvidada*} (CU-09 §4-§5): publico, sin cache y con un solo rechazo. Los casos de uso
 * son dobles declarados: la logica se prueba contra la base en {@code CU09ClaveOlvidada*Test}.
 */
@PruebaWeb(value = CuentaController.class)
@Import(CookieDeRefresco.class)
class ClaveOlvidadaWebTest {

    private static final UUID SOLICITUD = UUID.fromString("55555555-5555-4555-8555-555555555555");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private InvitacionesDeCuenta invitaciones;

    @MockitoBean
    private RecuperacionesDeAcceso recuperaciones;

    @MockitoBean
    private CambiarClaveDeCuenta cambioDeClave;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09RecuperarConAyuda recuperarConAyuda;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida frenarRecuperacion;

    @MockitoBean
    private CU09PedirClaveOlvidada pedirClaveOlvidada;

    @MockitoBean
    private CU09ConfirmarClaveOlvidada confirmarClaveOlvidada;

    @Test
    @DisplayName("correcto: pedir el codigo de la clave olvidada no pide sesion y no se cachea")
    void pedirClaveOlvidada() throws Exception {
        when(pedirClaveOlvidada.solicitar(any(), any())).thenReturn(new CU09PedirClaveOlvidada.Recibido(900, 120));
        for (String quien : List.of("\"telefonoE164\":\"+59170000001\"", "\"correo\":\"alguien@ejemplo.test\"")) {
            mvc.perform(post("/cuenta/clave-olvidada")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pedidoId\":\"" + SOLICITUD + "\",\"huellaDispositivo\":\"h\"," + quien + "}"))
                    .andExpect(status().isAccepted())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                    .andExpect(jsonPath("$.vigenciaSegundos").value(900))
                    .andExpect(jsonPath("$.esperaParaReenviarSegundos").value(120));
        }
    }

    @Test
    @DisplayName("invalido: ni telefono ni correo, o los dos, es 400 y no llega al caso de uso")
    void pedirClaveOlvidadaSinIdentificador() throws Exception {
        for (String quien : List.of("", ",\"telefonoE164\":\"+59170000001\",\"correo\":\"alguien@ejemplo.test\"")) {
            mvc.perform(post("/cuenta/clave-olvidada")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pedidoId\":\"" + SOLICITUD + "\",\"huellaDispositivo\":\"h\"" + quien + "}"))
                    .andExpect(status().isBadRequest());
        }
        org.mockito.Mockito.verifyNoInteractions(pedirClaveOlvidada);
    }

    @Test
    @DisplayName(
            "invalido: una huella con caracteres de control es 400 y no llega al caso de uso, exista o no la cuenta")
    void pedirConHuellaImposible() throws Exception {
        for (String huella : List.of("a\\u0000b", "a b", "")) {
            mvc.perform(post("/cuenta/clave-olvidada")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"pedidoId\":\"" + SOLICITUD + "\",\"telefonoE164\":\"+59170000001\","
                                    + "\"huellaDispositivo\":\"" + huella + "\"}"))
                    .andExpect(status().isBadRequest());
        }
        org.mockito.Mockito.verifyNoInteractions(pedirClaveOlvidada);
    }

    @Test
    @DisplayName("correcto e invalido: confirmar devuelve desde cuando se retira; el rechazo es 422 AP-CU09-04")
    void confirmarClaveOlvidada() throws Exception {
        String cuerpo =
                "{\"pedidoId\":\"" + SOLICITUD + "\",\"codigo\":\"00000000\",\"claveNueva\":\"una-clave-larga-1\"}";
        when(confirmarClaveOlvidada.confirmar(any(), any()))
                .thenReturn(new CU09ConfirmarClaveOlvidada.Resultado(
                        2, OffsetDateTime.of(2026, 12, 26, 10, 0, 0, 0, ZoneOffset.UTC), null))
                .thenReturn(new CU09ConfirmarClaveOlvidada.Resultado(
                        0, null, new ErrorDeNegocio(CodigoError.de(9, 4), "Ese codigo no es correcto o ya no sirve.")));

        mvc.perform(post("/cuenta/clave-olvidada/confirmacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sesionesCerradas").value(2))
                .andExpect(jsonPath("$.retirosDesde").exists());
        mvc.perform(post("/cuenta/clave-olvidada/confirmacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("AP-CU09-04")));
        mvc.perform(post("/cuenta/clave-olvidada/confirmacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo.replace("00000000", "1234")))
                .andExpect(status().isBadRequest());
    }
}
