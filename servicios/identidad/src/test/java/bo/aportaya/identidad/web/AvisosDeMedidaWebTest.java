package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida.SinAviso;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Situacion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-134 · quien informa un aviso y quien ve los casos que esperan. */
@PruebaWeb(IdentidadController.class)
@ConDoblesDeIdentidadApi
class AvisosDeMedidaWebTest {

    private static final UUID EXPEDIENTE = UUID.randomUUID();
    private static final String LISTA = "/identidad/medidas-cuenta/sin-aviso";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU134AvisarMedida avisos;

    private static MockHttpServletRequestBuilder informar(String resto) {
        return post("/identidad/medidas-cuenta/{id}/hechos-de-aviso", EXPEDIENTE)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"entregadaEn\":\"2026-12-25T15:00:00Z\"" + resto + "}");
    }

    @Test
    @DisplayName("403: ni el personal que propone la medida ni la propia persona informan un aviso")
    void soloNotificaciones() throws Exception {
        String hecho = ",\"mensajeId\":\"" + UUID.randomUUID() + "\",\"hecho\":\"VISTO_EN_BANDEJA\"";
        mvc.perform(informar(hecho).with(Sesiones.como("FRAUD_ANALYST", "PARTICIPANTES_MEDIDA_PROPONER")))
                .andExpect(status().isForbidden());
        mvc.perform(informar(hecho).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(informar(hecho)).andExpect(status().isUnauthorized());
        verifyNoInteractions(avisos);
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(
            strings = {
                "",
                ",\"hecho\":\"VISTO_EN_BANDEJA\"",
                ",\"mensajeId\":\"00000000-0000-4000-8000-000000000001\",\"hecho\":\"CORREO_RECHAZADO\"",
                ",\"mensajeId\":\"00000000-0000-4000-8000-000000000001\",\"hecho\":\"CORREO_ACEPTADO\",\"fuente\":\"REBOTE\""
            })
    @DisplayName("422: sin el hecho, sin el mensaje o con la fuente de mas o de menos no se anota")
    void incompleto(String resto) throws Exception {
        mvc.perform(informar(resto).with(Sesiones.como("SERVICIO_NOTIFICACIONES")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU134-13"));
        verifyNoInteractions(avisos);
    }

    @Test
    @DisplayName("200: la lista dice cuanto espera cada caso y como seguir; sin permiso de lectura, 403")
    void lista() throws Exception {
        var caso = new SinAviso(
                EXPEDIENTE, true, OffsetDateTime.parse("2026-12-20T15:00:00Z"), 5, Situacion.SIN_CONFIRMAR);
        when(avisos.sinAviso(any(), eq(1), any())).thenReturn(List.of(caso));
        when(avisos.sinAviso(any(), eq(50), any())).thenReturn(List.of(caso));
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO", "PARTICIPANTES_LEER");
        mvc.perform(get(LISTA).param("limite", "1").with(oficial))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medidas[0].dias").value(5))
                .andExpect(jsonPath("$.medidas[0].situacion").value("SIN_CONFIRMAR"))
                .andExpect(jsonPath("$.siguiente").value(EXPEDIENTE.toString()));
        mvc.perform(get(LISTA).with(oficial)).andExpect(jsonPath("$.siguiente").doesNotExist());
        mvc.perform(get(LISTA).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(get(LISTA).param("limite", "101").with(oficial)).andExpect(status().isBadRequest());
    }
}
