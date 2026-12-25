package bo.aportaya.aportes.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * D28 · {@code cobrarAporte} se retiro: {@code POST /aportes/obligaciones/{id}/pagos} responde 410 AP-CU21-11 con el
 * mensaje de actualizar la app y no hace nada. Los casos de uso son dobles sin
 * programar: si la ruta los tocara, el 410 no saldria.
 * Tres niveles: correcto (el cuerpo viejo de la app), limite (cuerpo vacio, sin clave de idempotencia) e invalido (sin
 * sesion, sin permiso).
 */
@PruebaWeb(AportesController.class)
class CobroRetiradoWebTest {

    private static final UUID OBLIGACION = UUID.fromString("d2800000-0000-4000-8000-000000000001");
    private static final String CUERPO_VIEJO =
            """
            {"monto":{"monto":"350.00","moneda":"BOB"},"canal":"BILLETERA_MOVIL","referenciaProveedor":"REF-1"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada conSaldo;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    private MockHttpServletRequestBuilder llamar(String cuerpo) {
        return post("/aportes/obligaciones/{id}/pagos", OBLIGACION)
                .header("Idempotency-Key", "d2800000-0000-4000-8000-0000000000ff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("Correcto · la app vieja con su cuerpo de siempre recibe 410 AP-CU21-11 y el mensaje de actualizar")
    void laAppViejaRecibe410() throws Exception {
        mvc.perform(llamar(CUERPO_VIEJO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-11"))
                .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("actualizala")))
                .andExpect(jsonPath("$.trazaId").exists());
    }

    @Test
    @DisplayName("Límite · sin cuerpo util y sin Idempotency-Key tambien es 410: la ruta no lee nada")
    void cuerpoVacioSinClave() throws Exception {
        mvc.perform(post("/aportes/obligaciones/{id}/pagos", OBLIGACION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-11"));
    }

    @Test
    @DisplayName("Inválido · sin sesion: 401, no 410")
    void sinSesion() throws Exception {
        mvc.perform(llamar(CUERPO_VIEJO)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Inválido · sin BILLETERA_OPERAR: 403, no 410")
    void sinPermiso() throws Exception {
        mvc.perform(llamar(CUERPO_VIEJO).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
    }
}
