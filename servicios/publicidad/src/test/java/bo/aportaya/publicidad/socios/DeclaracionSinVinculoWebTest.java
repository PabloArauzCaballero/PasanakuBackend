package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.DeclararSinVinculo;
import bo.aportaya.publicidad.web.SociosController;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-145 · R-PUB-54 · declarar que no se tiene relacion: solo quien firma por Tesoreria, con su sesion. */
@PruebaWeb(SociosController.class)
class DeclaracionSinVinculoWebTest {

    private static final String SOCIO = "00000000-0000-4000-8000-0000000000aa";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DeclararSinVinculo declarar;

    private static MockHttpServletRequestBuilder con(String cuerpo) {
        return post("/socios/{socioId}/declaraciones-sin-vinculo", SOCIO)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("correcto: Tesoreria declara por si misma (201)")
    void tesoreria() throws Exception {
        when(declarar.declarar(any(), anyBoolean(), any())).thenReturn(OffsetDateTime.parse("2027-12-30T00:00:00Z"));
        mvc.perform(con("{\"declaroNoTenerRelacion\":true}").with(Sesiones.como("BACKOFFICE", "TESORERIA_OPERAR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.venceEn").exists());
        mvc.perform(con("{\"declaroNoTenerRelacion\":true}")
                        .with(Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS_DECIDIR")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("invalido: otro permiso 403, sin token 401, y un campo de mas (nombrar a otra persona) 400")
    void rechazos() throws Exception {
        for (String permiso : new String[] {"PORTAL_SOCIO", "PUBLICIDAD_ANUNCIANTES", "AUDITORIA_LEER"}) {
            mvc.perform(con("{\"declaroNoTenerRelacion\":true}").with(Sesiones.como(permiso)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/socios/{socioId}/declaraciones-sin-vinculo", SOCIO)
                        .with(Sesiones.como("PORTAL_SOCIO"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"declaroNoTenerRelacion\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(con("{\"declaroNoTenerRelacion\":true}")).andExpect(status().isUnauthorized());
        mvc.perform(con("{\"declaroNoTenerRelacion\":true,\"declaranteId\":\"" + SOCIO + "\"}")
                        .with(Sesiones.como("BACKOFFICE", "TESORERIA_OPERAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(declarar);
    }
}
