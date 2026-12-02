package bo.aportaya.grupos.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU62Permutar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-62 · permutar el turno con otro participante, RETIRADO (ADR-059, 2026-12-02): el orden de cobro es inamovible
 * despues de iniciar el grupo. La ruta responde 410 {@code AP-CU62-06} sin efecto y sin preguntarle nada a
 * {@code aportes} ni al reglamento. Lo que sigue explicaba por que los tres hechos no los declaraba quien pide; ya no se
 * resuelve ninguno.
 *
 * <p>Historico: CU-62 · permutar el turno con otro participante.
 *
 * <p>Permutar cambia quién cobra primero, así que hay tres hechos que la decisión
 * necesita y que <b>ninguno lo declara quien pide</b>: si el solicitante está al día, si
 * la contraparte lo está, y si el reglamento del grupo lo permite. Los tres se resuelven
 * antes de llamar al caso de uso —dos preguntándole a {@code aportes}, uno consultando
 * el reglamento— y esta clase fija que lleguen así.
 *
 * <p>Si el estado de pagos viniera del cuerpo, cualquiera en mora se adelantaría el
 * turno diciendo que está al día.
 */
@PruebaWeb(
        value = TurnosController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
class TurnosControllerWebTest {

    private static final String CLAVE = "c3000000-0000-4000-8000-0000000000ff";

    private static final String PERMUTA =
            """
            {"turnoOrigenId":"c3000000-0000-4000-8000-000000000001",
             "turnoDestinoId":"c3000000-0000-4000-8000-000000000002",
             "contraparteId":"c3000000-0000-4000-8000-000000000003",
             "motivo":"Me cambia el mes de cobro por un gasto medico"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU62Permutar cu62;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @Test
    @DisplayName("CU-62 · 410 AP-CU62-06: la permuta se retiro, no se crea solicitud ni se consulta nada")
    void permutaRetirada() throws Exception {
        mvc.perform(post("/turnos/permutas")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PERMUTA))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU62-06"))
                .andExpect(jsonPath("$.solicitudId").doesNotExist());
        verifyNoInteractions(cu62, consultas, afuera);
    }

    @Test
    @DisplayName("CU-62 · sin sesion: 401, y tampoco se toca nada")
    void sinSesion() throws Exception {
        mvc.perform(post("/turnos/permutas")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PERMUTA))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu62, consultas, afuera);
    }
}
