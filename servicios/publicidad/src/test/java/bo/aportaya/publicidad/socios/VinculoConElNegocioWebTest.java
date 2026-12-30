package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.VinculosConElNegocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-145 · {@code consultarVinculoConElNegocio} por HTTP: solo nucleo pregunta, y la respuesta no dice mas que si o no. */
@PruebaWeb(SociosController.class)
class VinculoConElNegocioWebTest {

    private static final String SOCIO = "00000000-0000-4000-8000-0000000000aa";
    private static final String PERSONA = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final String RUTA = "/socios/interno/" + SOCIO + "/vinculos/" + PERSONA;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private VinculosConElNegocio vinculos;

    @Test
    @DisplayName("sin sesion 401; una persona, el operador u otro servicio, 403")
    void soloNucleo() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"PORTAL_SOCIO", "PUBLICIDAD_ANUNCIANTES", "SERVICIO_NOTIFICACIONES"}) {
            mvc.perform(get(RUTA).with(Sesiones.como(permiso))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(vinculos);
    }

    @Test
    @DisplayName("nucleo recibe solo si o no, con 12 meses si no pide otro plazo")
    void respuestaMinima() throws Exception {
        when(vinculos.consultar(any(), any(), anyInt(), any(), any()))
                .thenReturn(new VinculosConElNegocio.Respuesta(true, false));
        mvc.perform(get(RUTA).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isOk())
                .andExpect(content()
                        .json(
                                "{\"socioId\":\"" + SOCIO + "\",\"usuarioId\":\"" + PERSONA + "\",\"vinculado\":true}",
                                org.springframework.test.json.JsonCompareMode.STRICT));
        verify(vinculos).consultar(any(), any(), eq(12), any(), any());
    }

    @Test
    @DisplayName("meses fuera de 1 a 60 es 400, y un negocio que no existe, 404")
    void errores() throws Exception {
        for (String meses : new String[] {"0", "61", "-1", "x", "99999999999"}) {
            mvc.perform(get(RUTA).param("meses", meses).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                    .andExpect(status().isBadRequest());
        }
        when(vinculos.consultar(any(), any(), anyInt(), any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get(RUTA).param("meses", "60").with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isNotFound());
    }
}
