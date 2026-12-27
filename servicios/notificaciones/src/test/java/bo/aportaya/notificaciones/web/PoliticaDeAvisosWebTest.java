package bo.aportaya.notificaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos;
import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos.Vigente;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.PropuestaDePolitica;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-181 · el contrato del cambio de descanso y tope entre dos personas. */
@PruebaWeb(CampanasPushController.class)
class PoliticaDeAvisosWebTest {

    private static final UUID ID = UUID.fromString("e8000000-0000-4000-8000-000000000002");
    private static final String VALORES =
            "{\"descansoDesde\":\"21:00\",\"descansoHasta\":\"08:00\",\"maximoEnvios\":1,\"ventanaDias\":7}";
    private static final PoliticaDeMarketing HOY =
            new PoliticaDeMarketing(LocalTime.of(20, 0), LocalTime.of(9, 0), 2, 7, false);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU180GestionarCampanaPush gestion;

    @MockitoBean
    private CU182MedirCampanaPush medicion;

    @MockitoBean
    private CambiarPoliticaDeAvisos politica;

    private static Vigente conPropuestaDe(UUID quien) {
        return new Vigente(
                HOY,
                Optional.of(new PropuestaDePolitica(
                        ID,
                        new PoliticaDeMarketing(LocalTime.of(21, 0), LocalTime.of(8, 0), 1, 7, false),
                        "PENDIENTE",
                        quien,
                        OffsetDateTime.parse("2026-12-25T15:00:00Z"))));
    }

    private static MockHttpServletRequestBuilder enviar(String ruta, String cuerpo) {
        return post("/campanas-push/politica/propuestas" + ruta)
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("200: lo que rige y lo propuesto van por separado; dice si es propia, sin mostrar quien la pidio")
    void proponer() throws Exception {
        when(politica.proponer(any(), any(), any())).thenReturn(conPropuestaDe(Sesiones.USUARIO));
        mvc.perform(enviar("", VALORES).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUSH_CAMPANA_GESTIONAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descansoDesde").value("20:00"))
                .andExpect(jsonPath("$.propuesta.descansoDesde").value("21:00"))
                .andExpect(jsonPath("$.propuesta.esPropia").value(true))
                .andExpect(jsonPath("$.propuesta.propuestaPor").doesNotExist());

        when(politica.ver(any())).thenReturn(new Vigente(HOY, Optional.empty()));
        mvc.perform(get("/campanas-push/politica").with(Sesiones.como("APROBADOR_PUBLICIDAD", "PUSH_CAMPANA_APROBAR")))
                .andExpect(jsonPath("$.propuesta").doesNotExist());
    }

    @Test
    @DisplayName("409: quien la pidio no la aprueba")
    void mismaPersona() throws Exception {
        when(politica.aprobar(eq(ID), any())).thenThrow(new ConflictoDeEstado(CodigoError.de(181, 4), "Otra persona."));
        mvc.perform(enviar("/" + ID + "/aprobar", "")
                        .with(Sesiones.como("APROBADOR_PUBLICIDAD", "PUSH_CAMPANA_APROBAR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU181-04"));
    }

    @Test
    @DisplayName("401 sin sesion; 400 con un tope fuera de rango; 422 con el descanso vacio")
    void invalido() throws Exception {
        for (String ruta : new String[] {"", "/" + ID + "/aprobar", "/" + ID + "/rechazar"}) {
            mvc.perform(enviar(ruta, VALORES)).andExpect(status().isUnauthorized());
        }
        var gestiona = Sesiones.como("OPERADOR_PUBLICIDAD", "PUSH_CAMPANA_GESTIONAR");
        mvc.perform(enviar("", VALORES.replace("\"maximoEnvios\":1", "\"maximoEnvios\":31"))
                        .with(gestiona))
                .andExpect(status().isBadRequest());
        mvc.perform(enviar("", VALORES.replace("08:00", "21:00")).with(gestiona))
                .andExpect(status().isUnprocessableEntity());
        verifyNoInteractions(politica);
    }
}
