package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** {@code POST /sesiones} cuando el codigo por correo todavia no se puede volver a mandar: dice desde cuando. */
@PruebaWeb(
        value = SesionesController.class,
        properties = {
            "aportaya.acceso.intentos-maximos=5",
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.vigencia-sesion=PT8H",
        })
@org.springframework.context.annotation.Import(CookieDeRefresco.class)
class SesionesEsperaDelCodigoWebTest {

    private static final String CUERPO =
            """
            {"telefonoE164": "+59171234567", "credencial": "clave-sintetica-de-prueba",
             "huellaDispositivo": "huella-de-prueba", "plataforma": "ANDROID"}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU04Autenticar cu04;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private CU04StepUp cu04StepUp;

    @Test
    @DisplayName("CU-04 · si falta esperar para otro codigo, la respuesta lleva desde cuando")
    void desdeCuandoOtroCodigo() throws Exception {
        when(cu04.ejecutar(any(), any()))
                .thenReturn(ResultadoDeAutenticacion.codigoDesde(
                        CodigoError.de(4, 15), "Volve a pedirlo.", java.time.Instant.parse("2026-12-27T12:01:00Z")));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-15"))
                .andExpect(jsonPath("$.detalle.desde").value("2026-12-27T12:01:00Z"));
    }
}
