package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * R1-1 (#639): el representante legal viaja en el cuerpo del cribado y llega al caso de uso; el contrato lo valida
 * (nombre y documento acotados) y un representante sin nombre responde 422 AP-CU143-12 (no se da por limpio).
 */
@PruebaWeb(CribadosController.class)
class CribadosRepresentanteWebTest {

    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-000000000002";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID REPRESENTANTE = UUID.fromString("00000000-0000-4000-8000-0000000000bb");
    private static final String BASE = "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"" + SOCIO
            + "\",\"razonSocial\":\"Socio Sintetico SRL\",\"nit\":\"1234567\",\"representanteUsuarioId\":\""
            + REPRESENTANTE + "\"";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CribadosDePersonasWeb cribadosDePersonas;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143DecidirCoincidencia decidir;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas control;

    @MockitoBean
    private LiberarSalidas liberar;

    private static MockHttpServletRequestBuilder cribarCon(String cuerpo) {
        return post("/cribados")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("el nombre y el documento del representante llegan al caso de uso (y la respuesta no los devuelve)")
    void representanteLlegaAlCasoDeUso() throws Exception {
        when(cribar.ejecutar(eq(UUID.fromString(CLAVE)), any(), any()))
                .thenReturn(new FichaDeCribado(
                        UUID.randomUUID(),
                        "PERSONA_JURIDICA",
                        SOCIO,
                        "SIN_COINCIDENCIA",
                        0,
                        "DOBLE",
                        true,
                        null,
                        OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC),
                        null));
        mvc.perform(cribarCon(BASE + ",\"representanteNombre\":\"Maria Sintetica Rojas\","
                                + "\"representanteDocumento\":\"7654321\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.listasSimuladas").value(true))
                .andExpect(jsonPath("$.representanteNombre").doesNotExist());
        ArgumentCaptor<CU143CribarContraparte.Entrada> entrada =
                ArgumentCaptor.forClass(CU143CribarContraparte.Entrada.class);
        verify(cribar).ejecutar(eq(UUID.fromString(CLAVE)), entrada.capture(), any());
        org.assertj.core.api.Assertions.assertThat(entrada.getValue().representanteUsuarioId())
                .isEqualTo(REPRESENTANTE);
        org.assertj.core.api.Assertions.assertThat(entrada.getValue().representanteNombre())
                .isEqualTo("Maria Sintetica Rojas");
        org.assertj.core.api.Assertions.assertThat(entrada.getValue().representanteDocumento())
                .isEqualTo("7654321");
    }

    @Test
    @DisplayName("representante sin nombre: el caso de uso lo rechaza y sale 422 AP-CU143-12")
    void representanteSinNombre422() throws Exception {
        when(cribar.ejecutar(any(), any(), any())).thenThrow(new CU143CribarContraparte.RepresentanteSinDatos());
        mvc.perform(cribarCon(BASE + "}").with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-12"));
    }

    @Test
    @DisplayName("nombre de 1 caracter, documento con simbolos o nombre de 151 caracteres: 400 sin cribar")
    void representanteFueraDelContrato() throws Exception {
        var servicio = Sesiones.como("SERVICIO_PUBLICIDAD");
        mvc.perform(cribarCon(BASE + ",\"representanteNombre\":\"M\"}").with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(cribarCon(
                                BASE
                                        + ",\"representanteNombre\":\"Maria Sintetica\",\"representanteDocumento\":\"12 34;--\"}")
                        .with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(cribarCon(BASE + ",\"representanteNombre\":\"" + "a".repeat(151) + "\"}")
                        .with(servicio))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cribar);
    }

    @Test
    @DisplayName("quien no es SERVICIO_PUBLICIDAD no criba con representante: sin token 401, oficial 403")
    void autorizacionNegativa() throws Exception {
        String cuerpo = BASE + ",\"representanteNombre\":\"Maria Sintetica\"}";
        mvc.perform(cribarCon(cuerpo)).andExpect(status().isUnauthorized());
        mvc.perform(cribarCon(cuerpo).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cribar);
    }

    @Test
    @DisplayName("un beneficiario final sin su nombre, sin su documento o con otro campo: 400 sin cribar")
    void beneficiarioIncompleto() throws Exception {
        String negocio = "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"" + SOCIO
                + "\",\"razonSocial\":\"Socio Sintetico SRL\",\"nit\":\"1234567\",\"beneficiario\":";
        for (String beneficiario : new String[] {
            "{\"nombre\":\"Persona Sintetica\"}",
            "{\"documento\":\"1000001\"}",
            "{\"nombre\":\"Persona Sintetica\",\"documento\":\"1\"}",
            "{\"nombre\":\"Persona Sintetica\",\"documento\":\"1000001\",\"usuarioId\":\"" + SOCIO + "\"}"
        }) {
            mvc.perform(cribarCon(negocio + beneficiario + "}").with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cribar);
    }
}
