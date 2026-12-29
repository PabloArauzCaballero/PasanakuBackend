package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-143 (2.3.0) · la segunda persona devuelve las salidas: solo el oficial, y la respuesta no dice de quien ni por que. */
@PruebaWeb(CribadosController.class)
class LiberacionDeSalidasWebTest {

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia decidir;

    private static final UUID CRIBADO = UUID.fromString("00000000-0000-4000-8000-0000000000c1");
    private static final UUID PERSONA = UUID.fromString("00000000-0000-4000-8000-0000000000c2");
    private static final OffsetDateTime CUANDO = OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CribadosDePersonasWeb cribadosDePersonas;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143ResolverCribado resolver;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas control;

    @MockitoBean
    private LiberarSalidas liberar;

    private static MockHttpServletRequestBuilder liberarCon(String cuerpo) {
        return post("/cribados/{id}/liberacion-de-salidas", CRIBADO)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("200 para el oficial; 404 si no hay nada que liberar")
    void libera() throws Exception {
        when(liberar.ejecutar(eq(CRIBADO), any(), any()))
                .thenReturn(Optional.of(FichasDeCribado.deSocio(CRIBADO, PERSONA, "DESCARTADA", 1, CUANDO, CUANDO)))
                .thenReturn(Optional.empty());
        String cuerpo = "{\"fundamento\":\"homonimo verificado\"}";
        mvc.perform(liberarCon(cuerpo).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("DESCARTADA"))
                .andExpect(jsonPath("$.fundamento").doesNotExist());
        mvc.perform(liberarCon(cuerpo).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sin token 401; una persona, un servicio, soporte o tesoreria 403; fundamento corto 400")
    void otrosNo() throws Exception {
        String cuerpo = "{\"fundamento\":\"homonimo verificado\"}";
        mvc.perform(liberarCon(cuerpo)).andExpect(status().isUnauthorized());
        for (String rol :
                new String[] {"PARTICIPANTE", "SERVICIO_PUBLICIDAD", "SOPORTE", "TESORERIA", "OFICIAL_CUMPLIMIENTO"}) {
            mvc.perform(liberarCon(cuerpo).with(Sesiones.como(rol))).andExpect(status().isForbidden());
        }
        mvc.perform(liberarCon(cuerpo).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(liberarCon("{\"fundamento\":\"ok\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(liberar);
    }

    @Test
    @DisplayName("el oficial de cumplimiento no pide cribados (los pide publicidad): 403")
    void oficialNoCriba() throws Exception {
        String cuerpo = "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"" + PERSONA
                + "\",\"razonSocial\":\"Socio Sintetico SRL\",\"nit\":\"1234567\"}";
        mvc.perform(post("/cribados")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo)
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cribar, consultar, resolver, liberar);
    }
}
