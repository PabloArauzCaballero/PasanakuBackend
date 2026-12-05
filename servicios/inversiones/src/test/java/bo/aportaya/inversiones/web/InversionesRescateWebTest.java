package bo.aportaya.inversiones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.inversiones.aplicacion.VistaRescate;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;

/** El contrato HTTP de los rescates de InversionesController (CU-124): el corte, las cuotas y la doble disponibilidad. */
@PruebaWeb(InversionesController.class)
@Import({OperacionesDeLaInversion.class, AnalisisDeLaInversion.class})
class InversionesRescateWebTest extends BaseWebInversiones {

    @Test
    @DisplayName("CU-124 · 201 con el corte y el estado PENDIENTE; las cuotas vienen como cadena a seis decimales")
    void rescate() throws Exception {
        when(cu124.solicitar(any(), any()))
                .thenReturn(new VistaRescate(
                        RESCATE,
                        POSICION,
                        "PARCIAL",
                        "PENDIENTE",
                        new BigDecimal("4.000000"),
                        LocalDate.of(2026, 10, 12),
                        null,
                        null,
                        null,
                        "Rescate pendiente: el dinero NO esta disponible hasta que el aliado confirme los fondos."));

        mvc.perform(post("/inversiones/posiciones/{id}/rescates", POSICION)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cuotas\":\"4.000000\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.corte.fechaValor").value("2026-10-12"))
                .andExpect(jsonPath("$.cuotas").value("4.000000"));
    }

    @ParameterizedTest(name = "400 · cuotas invalidas: {0}")
    @ValueSource(strings = {"4", "4.0", "-1.000000", "cuatro"})
    @DisplayName("CU-124 · cuotas que no son cadena decimal a seis decimales no llegan al caso de uso")
    void cuotasInvalidas(String cuotas) throws Exception {
        mvc.perform(post("/inversiones/posiciones/{id}/rescates", POSICION)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cuotas\":\"" + cuotas + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu124);
    }

    @Test
    @DisplayName("CU-124 · el rechazo por doble disponibilidad sale como 422 AP-CU124-02")
    void dobleDisponibilidad() throws Exception {
        when(cu124.solicitar(any(), any())).thenThrow(new ErrorDeNegocio(CodigoError.de(124, 2), "ya comprometidas"));

        mvc.perform(post("/inversiones/posiciones/{id}/rescates", POSICION)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cuotas\":\"4.000000\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU124-02"));
    }
}
