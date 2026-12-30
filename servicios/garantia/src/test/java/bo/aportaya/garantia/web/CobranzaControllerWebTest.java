package bo.aportaya.garantia.web;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-27 · la restricción de un deudor, y cómo se sale de ella.
 *
 * <p>Una restricción es una sanción, y el patrón de {@code debido-proceso} exige que
 * <b>se pueda levantar</b> y que el afectado sepa <b>qué tiene que pagar</b> para que se
 * levante. Eso último es lo que fija esta clase: {@code montoQueLaLevanta} viaja
 * siempre, como cadena decimal. Una restricción sin salida escrita es una restricción
 * perpetua de hecho.
 */
@PruebaWeb(CobranzaController.class)
class CobranzaControllerWebTest {

    private static final UUID USUARIO = UUID.fromString("b4000000-0000-4000-8000-000000000001");
    private static final UUID RESTRICCION = UUID.fromString("b4000000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarRestriccion restricciones;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private ApelacionDelDescargo apelacionDelDescargo;

    @Test
    @DisplayName("CU-27 · 200 con la restricción vigente y CUÁNTO hay que pagar para levantarla")
    void restriccionVigenteDiceComoSalir() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(
                        new ConsultarRestriccion.Restriccion(true, "TOTAL", List.of(Dinero.de("700.00", Moneda.BOB))));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigente").value(true))
                .andExpect(jsonPath("$.nivel").value("TOTAL"))
                // Sin este monto, la restriccion no tiene salida escrita y en los hechos
                // es perpetua.
                .andExpect(jsonPath("$.montoQueLaLevanta").value("700.00"));
    }

    @Test
    @DisplayName("CU-27 · sin restricción vigente, el monto es cero y no nulo")
    void sinRestriccion() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(new ConsultarRestriccion.Restriccion(false, null, List.of()));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigente").value(false))
                // Cero y no ausente: el contrato lo marca obligatorio, y un cliente que
                // recibiera null tendria que adivinar si es cero o si no se sabe.
                .andExpect(jsonPath("$.montoQueLaLevanta").value("0.00"))
                // B-10: sin deuda no hay moneda que decir; viaja null (no ausente) y la lista vacia.
                .andExpect(jsonPath("$", hasKey("moneda")))
                .andExpect(jsonPath("$.moneda").value(nullValue()))
                .andExpect(jsonPath("$.porMoneda", hasSize(0)));
    }

    @Test
    @DisplayName("B-10 · deuda en una sola moneda (BOB): moneda BOB y una entrada en porMoneda")
    void unaSolaMonedaBob() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(new ConsultarRestriccion.Restriccion(
                        true, "LIMITADO", List.of(Dinero.de("700.00", Moneda.BOB))));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moneda").value("BOB"))
                .andExpect(jsonPath("$.montoQueLaLevanta").value("700.00"))
                .andExpect(jsonPath("$.porMoneda", hasSize(1)))
                .andExpect(jsonPath("$.porMoneda[0].moneda").value("BOB"))
                .andExpect(jsonPath("$.porMoneda[0].monto").value("700.00"));
    }

    @Test
    @DisplayName("B-10 · deuda en una sola moneda (USD): la moneda sale de la deuda, no de un BOB fijo")
    void unaSolaMonedaUsd() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(new ConsultarRestriccion.Restriccion(
                        true, "LIMITADO", List.of(Dinero.de("45.50", Moneda.USD))));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moneda").value("USD"))
                .andExpect(jsonPath("$.montoQueLaLevanta").value("45.50"))
                .andExpect(jsonPath("$.porMoneda", hasSize(1)))
                .andExpect(jsonPath("$.porMoneda[0].moneda").value("USD"))
                .andExpect(jsonPath("$.porMoneda[0].monto").value("45.50"));
    }

    @Test
    @DisplayName(
            "B-10 · deudas en BOB y USD: moneda null, montoQueLaLevanta null y una suma correcta por moneda en porMoneda")
    void variasMonedas() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(new ConsultarRestriccion.Restriccion(
                        true, "LIMITADO", List.of(Dinero.de("700.00", Moneda.BOB), Dinero.de("45.50", Moneda.USD))));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasKey("moneda")))
                .andExpect(jsonPath("$.moneda").value(nullValue()))
                .andExpect(jsonPath("$.porMoneda", hasSize(2)))
                .andExpect(jsonPath("$.porMoneda[0].moneda").value("BOB"))
                .andExpect(jsonPath("$.porMoneda[0].monto").value("700.00"))
                .andExpect(jsonPath("$.porMoneda[1].moneda").value("USD"))
                .andExpect(jsonPath("$.porMoneda[1].monto").value("45.50"))
                // R7-20: el campo viejo sigue viajando (98.1.3, `required`), pero en null: no suma
                // monedas distintas (91.1.2). El contrato lo marca `deprecated` y manda a `porMoneda`.
                .andExpect(jsonPath("$", hasKey("montoQueLaLevanta")))
                .andExpect(jsonPath("$.montoQueLaLevanta").value(nullValue()));
    }

    @Test
    @DisplayName("CU-27 · restricción ajena: un organizador (GRUPO_ADMINISTRAR) o un participante no levantan la"
            + " restricción de otra persona: 403 y no se llega al caso de uso; sin sesión, 401")
    void levantarRestriccionAjenaRechazado() throws Exception {
        var cuerpo = "{\"motivo\":\"La deuda se regularizo\"}";
        mvc.perform(post("/cobranza/restricciones/{id}/levantamiento", RESTRICCION)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/cobranza/restricciones/{id}/levantamiento", RESTRICCION)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/cobranza/restricciones/{id}/levantamiento", RESTRICCION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu27);
    }

    @Test
    @DisplayName("CU-27 · levantar una restricción exige un motivo escrito")
    void levantarConMotivo() throws Exception {
        when(cu27.levantar(eq(RESTRICCION), any(), any())).thenReturn(true);

        mvc.perform(post("/cobranza/restricciones/{id}/levantamiento", RESTRICCION)
                        .with(Sesiones.como("BACKOFFICE", "COBRANZA_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"La deuda se regularizo el 2026-03-10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.levantada").value(true));

        // El motivo llega entero: es la constancia de por que se levanto una sancion.
        verify(cu27).levantar(eq(RESTRICCION), eq("La deuda se regularizo el 2026-03-10"), any());
    }

    @Test
    @DisplayName("CU-27 · 400: levantar sin motivo — una sanción no se levanta sin constancia")
    void levantarSinMotivo() throws Exception {
        mvc.perform(post("/cobranza/restricciones/{id}/levantamiento", RESTRICCION)
                        .with(Sesiones.como("BACKOFFICE", "COBRANZA_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu27);
    }

    @Test
    @DisplayName("CU-27 · 400: un identificador de usuario que no es un identificador")
    void usuarioQueNoEsUuid() throws Exception {
        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", "el-moroso")
                        .with(Sesiones.como("PARTICIPANTE", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(restricciones);
    }

    @Test
    @DisplayName("CU-27 · un participante consulta SU propia restricción sin administrar grupos")
    void participanteConsultaLoSuyo() throws Exception {
        when(restricciones.ejecutar(any(), any(), any()))
                .thenReturn(new ConsultarRestriccion.Restriccion(false, null, List.of()));

        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", Sesiones.USUARIO)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigente").value(false));
    }

    @ParameterizedTest
    @CsvSource({
        "PARTICIPANTE, PARTICIPANTE",
        "PARTICIPANTE, GRUPO_ADMINISTRAR",
        "ORGANIZADOR, GRUPO_ADMINISTRAR",
        "BACKOFFICE, GRUPO_ADMINISTRAR",
        "BACKOFFICE, COBRANZA_GESTIONAR"
    })
    @DisplayName("CU-27 · 403: la restricción de otra persona no la consulta nadie, con ningún rol, y no se lee nada")
    void nadieConsultaLaDeOtro(String rol, String permiso) throws Exception {
        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", USUARIO)
                        .with(Sesiones.como(rol, "PARTICIPANTE", permiso)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.vigente").doesNotExist())
                .andExpect(jsonPath("$.montoQueLaLevanta").doesNotExist());
        verifyNoInteractions(restricciones);
    }

    @Test
    @DisplayName("CU-27 · 401: sin sesión no se consulta ninguna")
    void sinSesion() throws Exception {
        mvc.perform(get("/cobranza/restricciones/vigentes/{id}", USUARIO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(restricciones);
    }
}
