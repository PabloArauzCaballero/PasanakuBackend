package bo.aportaya.tarifas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * La mitad PRODUCTORA del pacto {@code contratos/pactos/nucleo-financiero-tarifas-pago-por-qr-y-retiro.json}: el controlador
 * REAL, con CU-30 doblado, atiende lo que nucleo-financiero cotiza con el token de una persona. La mitad consumidora es
 * {@code CU12PactoTarifasTest} (nucleo-financiero).
 */
@PruebaWeb(ComisionesController.class)
class CotizarPagoPorQrYRetiroPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/nucleo-financiero-tarifas-pago-por-qr-y-retiro.json";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU30CotizarComision cu30;

    @MockitoBean
    private CU31DevengarComision cu31;

    @MockitoBean
    private CU33DevolverComision cu33;

    private JsonNode pacto;

    @BeforeEach
    void leer() throws Exception {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        pacto = JSON.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private static Dinero dinero(JsonNode d) {
        return Dinero.de(
                d.path("monto").asText(), Moneda.valueOf(d.path("moneda").asText()));
    }

    /** Lo que CU-30 devolveria para el ejemplo del pacto. */
    private static CU30CotizarComision.SalidaCotizacion salida(JsonNode ej) {
        List<CalculoDeComision.LineaDesglose> desglose = new ArrayList<>();
        for (JsonNode l : ej.path("desglose")) {
            desglose.add(new CalculoDeComision.LineaDesglose(
                    l.path("concepto").asText(), l.path("detalle").asText(), dinero(l.path("monto"))));
        }
        return new CU30CotizarComision.SalidaCotizacion(
                UUID.fromString(ej.path("cotizacionId").asText()),
                dinero(ej.path("montoComision")),
                dinero(ej.path("montoImpuesto")),
                dinero(ej.path("montoTotal")),
                desglose,
                OffsetDateTime.parse(ej.path("validaHasta").asText()),
                ej.path("esNueva").asBoolean());
    }

    private ResultActions pedir(JsonNode peticion, String... permisos) throws Exception {
        return mvc.perform(post(peticion.path("ruta").asText())
                .with(Sesiones.como("PARTICIPANTE", permisos))
                .header("Idempotency-Key", peticion.path("claveIdempotencia").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(peticion.path("cuerpo").toString()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"pago-por-qr", "retiro-con-costo", "recarga-con-costo"})
    @DisplayName("pacto · correcto: la peticion es aceptada y la respuesta es exactamente el ejemplo")
    void correcto(String id) throws Exception {
        JsonNode i = interaccion(id);
        JsonNode ejemplo = i.at("/respuesta/ejemplo");
        when(cu30.cotizar(any(), any())).thenReturn(salida(ejemplo));

        var cuerpo = pedir(i.path("peticion"), "BILLETERA_OPERAR")
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(JSON.readTree(cuerpo)).isEqualTo(ejemplo);
        var entrada = ArgumentCaptor.forClass(CU30CotizarComision.EntradaCotizacion.class);
        verify(cu30).cotizar(entrada.capture(), any());
        assertThat(entrada.getValue().hechoGenerador())
                .isEqualTo(i.at("/peticion/cuerpo/hechoGenerador").asText());
        assertThat(entrada.getValue().montoBase()).isEqualByComparingTo(dinero(i.at("/peticion/cuerpo/montoBase")));
    }

    @Test
    @DisplayName(
            "pacto · invalido: una clave que no es UUID es 400, y sin BILLETERA_OPERAR es 403; el caso de uso ni se entera")
    void rechazos() throws Exception {
        JsonNode mala = interaccion("clave-que-no-es-uuid");
        pedir(mala.path("peticion"), "BILLETERA_OPERAR")
                .andExpect(status().is(mala.at("/respuesta/estado").asInt()))
                .andExpect(
                        jsonPath("$.codigo").value(mala.at("/respuesta/codigo").asText()));
        JsonNode sin = interaccion("sin-permiso");
        pedir(sin.path("peticion"), "OTRO_PERMISO")
                .andExpect(status().is(sin.at("/respuesta/estado").asInt()));
        verifyNoInteractions(cu30);
    }

    private ResultActions aceptar(JsonNode i, String... permisos) throws Exception {
        return mvc.perform(post(i.at("/peticion/ruta").asText()).with(Sesiones.como("PARTICIPANTE", permisos)))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"aceptar", "aceptar-otra-vez"})
    @DisplayName("pacto · correcto: aceptar contesta 200 las dos veces; `aceptada=false` dice que ya lo estaba")
    void aceptacion(String id) throws Exception {
        JsonNode i = interaccion(id);
        when(cu30.aceptar(any(), any()))
                .thenReturn(i.at("/respuesta/ejemplo/aceptada").asBoolean());

        var cuerpo =
                aceptar(i, "BILLETERA_OPERAR").andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JSON.readTree(cuerpo)).isEqualTo(i.at("/respuesta/ejemplo"));
    }

    @Test
    @DisplayName("pacto · invalido: la cotizacion de otra cuenta no se acepta (422 AP-CU30-02)")
    void aceptarLaAjena() throws Exception {
        JsonNode i = interaccion("aceptar-la-de-otra-cuenta");
        // Que CU-30 la niega de verdad, con la base, lo prueba CU30CotizacionAjenaTest.
        when(cu30.aceptar(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(30, 2), "Esa cotizacion no existe."));

        aceptar(i, "BILLETERA_OPERAR")
                .andExpect(jsonPath("$.codigo").value(i.at("/respuesta/codigo").asText()));
    }
}
