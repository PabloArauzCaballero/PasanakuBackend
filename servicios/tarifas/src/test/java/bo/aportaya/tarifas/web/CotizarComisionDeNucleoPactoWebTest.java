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
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tngtech.archunit.core.importer.ClassFileImporter;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * La mitad PRODUCTORA del pacto {@code contratos/pactos/nucleo-financiero-tarifas-cotizar-comision.json}: el controlador
 * REAL, con CU-30 doblado, atiende la cotizacion que nucleo-financiero pide al pagarle a un aliado, con la identidad de
 * servicio de publicidad TAL COMO la emite identidad (rol {@code BACKOFFICE}, permiso {@code SERVICIO_PUBLICIDAD}).
 * La mitad consumidora es {@code CU13PactoTarifasTest} (nucleo-financiero).
 */
@PruebaWeb(ComisionesController.class)
class CotizarComisionDeNucleoPactoWebTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/nucleo-financiero-tarifas-cotizar-comision.json";
    private static final String SERVICIO = "SERVICIO_PUBLICIDAD";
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

    private ResultActions pedir(JsonNode peticion, RequestPostProcessor quien) throws Exception {
        return mvc.perform(post(peticion.path("ruta").asText())
                .with(quien)
                .header("Idempotency-Key", peticion.path("claveIdempotencia").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(peticion.path("cuerpo").toString()));
    }

    private ResultActions pedir(JsonNode peticion) throws Exception {
        assertThat(peticion.path("identidad").asText()).isEqualTo(SERVICIO);
        return pedir(peticion, Sesiones.comoServicio(SERVICIO));
    }

    @Test
    @DisplayName(
            "pacto · correcto: el servicio publicidad cotiza la compra a un aliado y recibe exactamente el ejemplo")
    void correcto() throws Exception {
        JsonNode i = interaccion("pago-al-aliado");
        JsonNode ejemplo = i.at("/respuesta/ejemplo");
        when(cu30.cotizar(any(), any())).thenReturn(salida(ejemplo));

        var cuerpo = pedir(i.path("peticion"))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(JSON.readTree(cuerpo)).isEqualTo(ejemplo);
        var entrada = ArgumentCaptor.forClass(CU30CotizarComision.EntradaCotizacion.class);
        verify(cu30).cotizar(entrada.capture(), any());
        assertThat(entrada.getValue().hechoGenerador()).isEqualTo("COMPRA_A_ALIADO");
        assertThat(entrada.getValue().claveIdempotencia())
                .isEqualTo(i.at("/peticion/claveIdempotencia").asText());
        assertThat(entrada.getValue().montoBase()).isEqualByComparingTo(Dinero.de("120.00", Moneda.BOB));
    }

    @Test
    @DisplayName("pacto · limite: sin concepto para la compra responde 422 AP-CU30-01, que nucleo no lee como precio")
    void sinConcepto() throws Exception {
        JsonNode i = interaccion("sin-concepto");
        when(cu30.cotizar(any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(30, 1), "No hay concepto para ese hecho."));

        pedir(i.path("peticion"))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andExpect(jsonPath("$.codigo").value(i.at("/respuesta/codigo").asText()));
    }

    @Test
    @DisplayName("pacto · invalido: una clave que no es UUID es 400 y el caso de uso ni se entera")
    void claveQueNoEsUuid() throws Exception {
        JsonNode i = interaccion("clave-que-no-es-uuid");

        pedir(i.path("peticion"))
                .andExpect(status().is(i.at("/respuesta/estado").asInt()))
                .andExpect(jsonPath("$.codigo").value(i.at("/respuesta/codigo").asText()));
        verifyNoInteractions(cu30);
    }

    @ParameterizedTest(name = "hecho {0}")
    @ValueSource(
            strings = {
                "RETIRO_EJECUTADO",
                "RECARGA_ACREDITADA",
                "APORTE_ACREDITADO",
                "COBRO_POR_QR",
                "compra_a_aliado",
                "OTRO"
            })
    @DisplayName("autorizacion: el servicio publicidad no cotiza ningun hecho que no sea COMPRA_A_ALIADO (403)")
    void elServicioSoloCotizaLaCompra(String hecho) throws Exception {
        var peticion = (ObjectNode)
                interaccion("servicio-con-otro-hecho").path("peticion").deepCopy();
        ((ObjectNode) peticion.path("cuerpo")).put("hechoGenerador", hecho);

        pedir(peticion).andExpect(status().isForbidden());
        verifyNoInteractions(cu30);
    }

    @Test
    @DisplayName("autorizacion: el servicio publicidad no acepta cotizaciones ni pide o autoriza devoluciones (403)")
    void elServicioNoAbreOtrasRutas() throws Exception {
        for (String ruta : List.of(
                "/comisiones/cotizaciones/" + CLAVE + "/aceptacion",
                "/comisiones/" + CLAVE + "/devoluciones",
                "/comisiones/devoluciones/" + CLAVE + "/autorizacion")) {
            mvc.perform(post(ruta)
                            .with(Sesiones.comoServicio(SERVICIO))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                    "{\"motivo\":\"ERROR_DE_TARIFA\",\"detalle\":\"prueba\",\"monto\":{\"monto\":\"1.00\","
                                            + "\"moneda\":\"BOB\"},\"forma\":\"ABONO_BILLETERA\"}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu30, cu33);
    }

    @Test
    @DisplayName(
            "autorizacion: otro servicio, un operador y una persona sin BILLETERA_OPERAR siguen en 403; sin token, 401")
    void nadieMasEntra() throws Exception {
        JsonNode peticion = interaccion("pago-al-aliado").path("peticion");
        for (var quien : List.of(
                Sesiones.comoServicio("SERVICIO_GARANTIA"),
                Sesiones.comoServicio("SERVICIO_NUCLEO_FINANCIERO"),
                Sesiones.como("BACKOFFICE"),
                Sesiones.como("PARTICIPANTE"),
                Sesiones.como("SOCIO_COMERCIAL"))) {
            pedir(peticion, quien).andExpect(status().isForbidden());
        }
        mvc.perform(post("/comisiones/cotizaciones")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(peticion.path("cuerpo").toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu30);
    }

    @Test
    @DisplayName("autorizacion: una persona con BILLETERA_OPERAR sigue cotizando cualquier hecho, como antes")
    void laPersonaSigueIgual() throws Exception {
        when(cu30.cotizar(any(), any()))
                .thenReturn(salida(interaccion("pago-al-aliado").at("/respuesta/ejemplo")));

        pedir(
                        interaccion("servicio-con-otro-hecho").path("peticion"),
                        Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName(
            "autorizacion: SERVICIO_PUBLICIDAD solo cotiza y consulta impuestos (condicion 155); ninguna otra ruta de tarifas lo nombra")
    void soloEsasDosRutasLoNombran() {
        var abiertas = new ClassFileImporter()
                .importPackagesOf(ComisionesController.class).stream()
                        .flatMap(c -> c.getMethods().stream())
                        .filter(m -> m.tryGetAnnotationOfType(PermisoAlternativo.class)
                                        .map(a -> List.of(a.value()).contains(SERVICIO))
                                        .orElse(false)
                                || m.tryGetAnnotationOfType(Permiso.class)
                                        .map(a -> SERVICIO.equals(a.value()))
                                        .orElse(false))
                        .map(m -> m.getOwner().getSimpleName() + "." + m.getName())
                        .toList();
        assertThat(abiertas)
                .containsExactlyInAnyOrder(
                        "ComisionesController.cotizarComision", "FacturasController.calcularImpuestos");
    }
}
