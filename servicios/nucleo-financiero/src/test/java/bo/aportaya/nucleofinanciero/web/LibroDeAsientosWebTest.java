package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoConLineas;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoNoEncontrado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Linea;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-24 · el libro de asientos por HTTP (2.2.0). El filtro y el rastro contra la base: {@code CU24LibroDeAsientosTest}. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class LibroDeAsientosWebTest {

    private static final UUID ASIENTO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000071");
    private static final UUID ORIGINAL = UUID.fromString("eeeeeeee-0000-4000-8000-000000000072");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarLibroDeAsientos libro;

    private static AsientoConLineas contraAsiento() {
        return new AsientoConLineas(
                new AsientoDelLibro(
                        ASIENTO,
                        42,
                        OffsetDateTime.parse("2026-12-25T12:00:00Z"),
                        "Reversa sintetica",
                        "BILLETERA",
                        UUID.fromString("eeeeeeee-0000-4000-8000-000000000073"),
                        Optional.empty(),
                        "CONFIRMADO",
                        Optional.of(ORIGINAL),
                        Optional.empty(),
                        Optional.empty()),
                List.of(
                        new Linea("1.1.01", "Custodia", new BigDecimal("98.00"), new BigDecimal("0.00"), "BOB"),
                        new Linea("4.1.01", "Ingresos", new BigDecimal("2.00"), new BigDecimal("0.00"), "BOB"),
                        new Linea("2.1.01", "Saldos", new BigDecimal("0.00"), new BigDecimal("100.00"), "BOB")));
    }

    @Test
    @DisplayName("libro de asientos · 200 con lineas, totales sumados, a quien reversa y desde donde seguir")
    void listar() throws Exception {
        when(libro.listar(any(), eq(1), any(), any()))
                .thenReturn(new ConsultarLibroDeAsientos.Pagina(List.of(contraAsiento()), Optional.of(42L)));

        mvc.perform(get("/contabilidad/asientos")
                        .param("limite", "1")
                        .with(Sesiones.como("BACKOFFICE", "CONTABILIDAD_LIBRO_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].totalDebe").value("100.00"))
                .andExpect(jsonPath("$.items[0].totalHaber").value("100.00"))
                .andExpect(jsonPath("$.items[0].moneda").value("BOB"))
                .andExpect(jsonPath("$.items[0].reversaDe").value(ORIGINAL.toString()))
                .andExpect(jsonPath("$.items[0].situacion").value("REVERSA"))
                .andExpect(jsonPath("$.items[0].cuadra").value(true))
                .andExpect(jsonPath("$.items[0].lineas.length()").value(3))
                .andExpect(jsonPath("$.proximoAntesDeNumero").value(42));
    }

    @Test
    @DisplayName("libro de asientos · uno inexistente 404 AP-CU24-09")
    void inexistente() throws Exception {
        when(libro.ver(eq(ASIENTO), any(), any())).thenThrow(new AsientoNoEncontrado(ASIENTO));

        mvc.perform(get("/contabilidad/asientos/{id}", ASIENTO)
                        .with(Sesiones.como("AUDITOR", "CONTABILIDAD_LIBRO_LEER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU24-09"));
    }

    @Test
    @DisplayName("libro de asientos · sin sesion 401; una persona 403; ninguna llega a leer el mayor")
    void soloOperadores() throws Exception {
        mvc.perform(get("/contabilidad/asientos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/contabilidad/asientos").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/contabilidad/asientos/{id}", ASIENTO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(libro);
    }
}
