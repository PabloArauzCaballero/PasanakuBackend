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
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H3.S8.M3 · la mitad PRODUCTORA del pacto {@code contratos/pactos/aportes-tarifas-cotizar-comision.json}: el controlador
 * REAL de `cotizarComision`, con CU-30 doblado, acepta EXACTAMENTE la peticion que arma aportes y responde EXACTAMENTE el
 * ejemplo del pacto. Tres niveles: correcto (con comision y gratuito), limite (el cuerpo de aportes no trae descuento ni
 * segmento y llega vacio al caso de uso) e invalido (sin concepto 422 AP-CU30-01, sin permiso 403, sin token 401, un
 * descuento mayor que cero en la peticion llega al caso de uso, que es quien lo rechaza con AP-CU30-06 — probado contra
 * PostgreSQL real en {@code CU30SinDescuentosTest}). La mitad consumidora es {@code ComisionDePasanakuPorHttpTest} (aportes).
 */
@PruebaWeb(ComisionesController.class)
class CotizarComisionPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/aportes-tarifas-cotizar-comision.json";
    private static final String CLAVE = "c8300000-0000-4000-8000-0000000000ff";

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

    private org.springframework.test.web.servlet.ResultActions cotizar(JsonNode cuerpo, String... permisos)
            throws Exception {
        return mvc.perform(post("/comisiones/cotizaciones")
                .with(Sesiones.como("PARTICIPANTE", permisos))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo.toString()));
    }

    @Test
    @DisplayName(
            "pacto · correcto: la peticion de aportes es aceptada y la respuesta es EXACTAMENTE el ejemplo del pacto (con comision y gratuito)")
    void correcto() throws Exception {
        for (String id : List.of("con-comision", "gratuito")) {
            JsonNode i = interaccion(id);
            JsonNode ejemplo = i.at("/respuesta/ejemplo");
            when(cu30.cotizar(any(), any())).thenReturn(salida(ejemplo));

            var respuesta = cotizar(i.at("/peticion/cuerpo"), "BILLETERA_OPERAR")
                    .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                    .andReturn()
                    .getResponse();

            JsonNode recibido = JSON.readTree(respuesta.getContentAsString(StandardCharsets.UTF_8));
            assertThat(recibido).as(id).isEqualTo(ejemplo);
        }
    }

    @Test
    @DisplayName(
            "pacto · limite: lo que llega al caso de uso es la CUOTA como base, el periodo como referencia, la clave del encabezado, sin descuento ni segmento")
    void loQueLlegaAlCasoDeUso() throws Exception {
        JsonNode i = interaccion("con-comision");
        when(cu30.cotizar(any(), any())).thenReturn(salida(i.at("/respuesta/ejemplo")));

        cotizar(i.at("/peticion/cuerpo"), "BILLETERA_OPERAR").andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU30CotizarComision.EntradaCotizacion.class);
        verify(cu30).cotizar(capturada.capture(), any());
        var e = capturada.getValue();
        assertThat(e.claveIdempotencia()).isEqualTo(CLAVE);
        assertThat(e.codigoTarifario()).isEqualTo("GENERAL");
        assertThat(e.hechoGenerador()).isEqualTo("APORTE_ACREDITADO");
        assertThat(e.referenciaTipo()).isEqualTo("PERIODO");
        assertThat(e.referenciaId().toString())
                .isEqualTo(i.at("/peticion/cuerpo/referenciaId").asText());
        assertThat(e.montoBase()).isEqualByComparingTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(e.grupoId())
                .contains(UUID.fromString(i.at("/peticion/cuerpo/grupoId").asText()));
    }

    @Test
    @DisplayName(
            "pacto · invalido: sin concepto el caso de uso responde AP-CU30-01 y la API lo publica como 422 con ese codigo")
    void sinConcepto() throws Exception {
        JsonNode i = interaccion("sin-concepto");
        when(cu30.cotizar(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(30, 1), "No hay concepto para ese hecho."));

        cotizar(interaccion("con-comision").at("/peticion/cuerpo"), "BILLETERA_OPERAR")
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andExpect(jsonPath("$.codigo").value(i.at("/respuesta/codigo").asText()));
    }

    @Test
    @DisplayName("pacto · invalido: una clave que no es UUID es 400 y el caso de uso ni se entera")
    void claveQueNoEsUuid() throws Exception {
        JsonNode i = interaccion("clave-que-no-es-uuid");

        mvc.perform(post("/comisiones/cotizaciones")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .header(
                                "Idempotency-Key",
                                i.at("/peticion/claveIdempotencia").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(i.at("/peticion/cuerpo").toString()))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andExpect(jsonPath("$.codigo").value(i.at("/respuesta/codigo").asText()));
        verifyNoInteractions(cu30);
    }

    @Test
    @DisplayName("pacto · invalido: sin BILLETERA_OPERAR es 403 y sin token 401: el caso de uso ni se entera")
    void sinPermiso() throws Exception {
        JsonNode i = interaccion("sin-permiso");
        JsonNode cuerpo = interaccion("con-comision").at("/peticion/cuerpo");

        cotizar(cuerpo, "OTRO_PERMISO")
                .andExpect(status().is(i.at("/respuesta/estado").asInt()));
        mvc.perform(post("/comisiones/cotizaciones")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo.toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu30);
    }
}
