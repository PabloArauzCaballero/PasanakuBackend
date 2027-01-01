package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.garantia.web.CobranzaController;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.yaml.snakeyaml.Yaml;

/**
 * R7-31 · El pacto de {@code RestriccionVigente} 1.5.x (copia del consumidor {@code grupos}) y el esquema publicado en
 * {@code openapi/garantia.yaml}, con los ayudantes que arman la deuda real en PostgreSQL y leen la respuesta del
 * productor real. Las pruebas viven en {@link RestriccionVigenteProductorContratoTest}.
 */
abstract class BaseDelPactoRestriccionVigente extends BaseDeGarantia {

    protected static final ObjectMapper JSON =
            Jackson2ObjectMapperBuilder.json().build();

    /** Los cuatro campos que lee {@code grupos}; {@code nivel} es libre (el pacto usa otro catálogo de ejemplo). */
    protected static final List<String> LEIDOS_POR_EL_CONSUMIDOR =
            List.of("vigente", "montoQueLaLevanta", "moneda", "porMoneda");

    protected static JsonNode pacto;
    protected static Map<String, Object> esquema;

    protected final GestionRepositorio gestion = new GestionRepositorio();
    protected final ConsultarRestriccion consulta = new ConsultarRestriccion(
            new Datos(dsl),
            gestion,
            new DeudaDeLaPersona(new ExpedienteRepositorio()),
            new RestriccionesDeCobranza(),
            Reloj.delSistema());

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void leerContratos() throws IOException {
        try (InputStream in = BaseDelPactoRestriccionVigente.class.getResourceAsStream(
                "/contratos/garantia-1.5.0-restriccion-vigente.json")) {
            pacto = JSON.readTree(in);
        }
        try (InputStream in = BaseDelPactoRestriccionVigente.class.getResourceAsStream("/openapi/garantia.yaml")) {
            Map<String, Object> raiz = new Yaml().load(in);
            var componentes = (Map<String, Object>) raiz.get("components");
            var esquemas = (Map<String, Object>) componentes.get("schemas");
            esquema = (Map<String, Object>) esquemas.get("RestriccionVigente");
        }
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected JsonNode respuestaDelProductor(UUID usuario) throws Exception {
        SesionDeLaPeticion sesion = mock(SesionDeLaPeticion.class);
        ContextoSesion contexto = contextoDe(usuario);
        when(sesion.actual()).thenReturn(contexto);
        when(sesion.permisos()).thenReturn(Set.of("PARTICIPANTE"));
        var controlador = new CobranzaController(null, consulta, null, sesion);
        // El controlador real lee el origen de la peticion (rastro D9): se le da una peticion HTTP de verdad, no un
        // mock.
        var peticion = new org.springframework.mock.web.MockHttpServletRequest();
        peticion.setRemoteAddr("10.0.0.8");
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(peticion));
        org.springframework.http.ResponseEntity<?> respuesta;
        try {
            respuesta = transaccion.execute(t -> controlador.consultarRestriccion(usuario));
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
        assertThat(respuesta.getStatusCode().value()).isEqualTo(200);
        return JSON.readTree(JSON.writeValueAsString(respuesta.getBody()));
    }

    protected void assertComoElEjemplo(JsonNode cuerpo, String nombre) {
        JsonNode esperado = ejemplo(nombre);
        for (String campo : LEIDOS_POR_EL_CONSUMIDOR) {
            assertThat(cuerpo.has(campo)).as("%s trae %s", nombre, campo).isTrue();
            assertThat(cuerpo.get(campo)).as("%s.%s", nombre, campo).isEqualTo(esperado.get(campo));
        }
    }

    protected static JsonNode ejemplo(String nombre) {
        JsonNode e = pacto.path("ejemplos").path(nombre);
        assertThat(e.isObject()).as("el pacto trae el ejemplo " + nombre).isTrue();
        return e;
    }

    @SuppressWarnings("unchecked")
    protected static List<String> requeridos() {
        return (List<String>) esquema.get("required");
    }

    @SuppressWarnings("unchecked")
    protected static Map<String, Object> propiedad(String nombre) {
        return (Map<String, Object>) ((Map<String, Object>) esquema.get("properties")).get(nombre);
    }

    protected static String patronDelMonto() {
        return (String) propiedad("montoQueLaLevanta").get("pattern");
    }

    /** Lo que el esquema publicado exige de {@code RestriccionVigente}, sin una librería de esquemas nueva. */
    @SuppressWarnings("unchecked")
    protected static List<String> violacionesDelEsquema(JsonNode cuerpo) {
        List<String> violaciones = new ArrayList<>();
        var propiedades = ((Map<String, Object>) esquema.get("properties")).keySet();
        for (String requerido : requeridos()) {
            if (!cuerpo.has(requerido)) violaciones.add("falta " + requerido);
        }
        if (Boolean.FALSE.equals(esquema.get("additionalProperties"))) {
            cuerpo.fieldNames().forEachRemaining(campo -> {
                if (!propiedades.contains(campo)) violaciones.add("campo no declarado " + campo);
            });
        }
        if (cuerpo.has("vigente") && !cuerpo.get("vigente").isBoolean()) violaciones.add("vigente no es boolean");
        JsonNode monto = cuerpo.get("montoQueLaLevanta");
        if (monto != null && !monto.isNull()) {
            if (!monto.isTextual() || !Pattern.matches(patronDelMonto(), monto.asText())) {
                violaciones.add("montoQueLaLevanta fuera del patron: " + monto);
            }
        }
        JsonNode moneda = cuerpo.get("moneda");
        if (moneda != null) {
            List<Object> valores = (List<Object>) propiedad("moneda").get("enum");
            Object valor = moneda.isNull() ? null : moneda.asText();
            if (!valores.contains(valor)) violaciones.add("moneda fuera del enum: " + moneda);
        }
        JsonNode porMoneda = cuerpo.get("porMoneda");
        if (porMoneda != null) {
            if (!porMoneda.isArray()) violaciones.add("porMoneda no es lista");
            porMoneda.forEach(d -> {
                if (!d.path("monto").isTextual() || !d.path("moneda").isTextual()) {
                    violaciones.add("porMoneda con un Dinero incompleto: " + d);
                }
            });
        }
        return violaciones;
    }

    protected UUID expediente(UUID usuario) {
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var escenario = fixtura.escenario(usuario);
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + SufijoUnico.nuevo(),
                                usuario,
                                escenario.participanteId(),
                                escenario.grupoId(),
                                escenario.periodoId(),
                                escenario.cupoId(),
                                escenario.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                Dinero.de("500.00", Moneda.BOB),
                                30,
                                true,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        ComoElServicio.operador(gestor)))
                .expedienteId();
    }

    protected void restringir(UUID usuario, Dinero adeudado) {
        gestion.restringir(
                dslFixtura,
                usuario,
                null, // sin expediente de origen: la base no deja restringir por uno que no esta firme (R-GAR-21)
                "Deuda sin regularizar",
                "LIMITADO",
                adeudado,
                OffsetDateTime.now().minusDays(1),
                null);
    }
}
