package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.ConsultarRestriccion;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.web.CobranzaController;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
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
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.yaml.snakeyaml.Yaml;

/**
 * R7-31 (REV-7, Media) · Prueba de contrato del LADO PRODUCTOR de {@code RestriccionVigente} 1.5.x.
 *
 * <p>El consumidor ({@code grupos}, EJEC-11) fijó en {@code HechosRestriccionGarantiaContratoTest} cómo lee esta
 * respuesta, contra los ejemplos de {@code contratos/garantia-1.5.0-restriccion-vigente.json}. Este archivo es una
 * COPIA byte a byte del pacto del consumidor (rama {@code origin/claude/mvp-ejec11-orden-por-calificacion} @
 * {@code 6284dff4}, sha256 {@code c4b566ee…}): si el consumidor lo cambia, la copia tiene que cambiar con él.
 *
 * <p>Acá corre el productor REAL: la deuda y la restricción se escriben en PostgreSQL, la consulta real
 * ({@link ConsultarRestriccion} con {@link GestionRepositorio#deudaViva}) las lee, el controlador real
 * ({@link CobranzaController}) arma el cuerpo y Jackson lo serializa con la configuración por omisión de Spring.
 * Lo único doble es la sesión de la petición (el usuario que consulta lo suyo). El JSON resultante se compara con:
 *
 * <ul>
 *   <li>el esquema {@code RestriccionVigente} del contrato publicado ({@code openapi/garantia.yaml}): requeridos,
 *       {@code additionalProperties: false}, patrón del monto y enum de la moneda;
 *   <li>los ejemplos del pacto que el consumidor da por válidos (correcto y límite), campo por campo en lo que el
 *       consumidor lee: {@code vigente}, {@code montoQueLaLevanta}, {@code moneda} y {@code porMoneda};
 *   <li>los ejemplos que el consumidor trata como inválidos: el productor nunca los emite.
 * </ul>
 *
 * <p>No cubre: el proceso HTTP real de garantía con su token (lo cubre {@code CobranzaControllerWebTest} con el
 * ObjectMapper del contexto MVC) ni el consumidor real llamando a este productor levantado (integración pendiente).
 */
class RestriccionVigenteProductorContratoTest extends BaseDeGarantia {

    private static final ObjectMapper JSON = Jackson2ObjectMapperBuilder.json().build();

    /** Los cuatro campos que lee {@code grupos}; {@code nivel} es libre (el pacto usa otro catálogo de ejemplo). */
    private static final List<String> LEIDOS_POR_EL_CONSUMIDOR =
            List.of("vigente", "montoQueLaLevanta", "moneda", "porMoneda");

    private static JsonNode pacto;
    private static Map<String, Object> esquema;

    private final GestionRepositorio gestion = new GestionRepositorio();
    private final ConsultarRestriccion consulta = new ConsultarRestriccion(new Datos(dsl), gestion, Reloj.delSistema());

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void leerContratos() throws IOException {
        try (InputStream in = RestriccionVigenteProductorContratoTest.class.getResourceAsStream(
                "/contratos/garantia-1.5.0-restriccion-vigente.json")) {
            pacto = JSON.readTree(in);
        }
        try (InputStream in =
                RestriccionVigenteProductorContratoTest.class.getResourceAsStream("/openapi/garantia.yaml")) {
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

    // ------------------------------------------------------------------ correcto

    @Test
    @DisplayName("correcto · deuda viva en una sola moneda: el productor emite lo que el pacto llama conMontoUnaMoneda")
    void unaMoneda() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID e1 = expediente(usuario);
        fixturaDeDeudor.deuda(e1, "450.00", Moneda.BOB, "VIGENTE");
        restringir(usuario, e1, Dinero.de("450.00", Moneda.BOB));

        JsonNode cuerpo = respuestaDelProductor(usuario);

        assertThat(violacionesDelEsquema(cuerpo)).isEmpty();
        assertComoElEjemplo(cuerpo, "conMontoUnaMoneda");
        assertThat(cuerpo.get("montoQueLaLevanta").isTextual()).isTrue();
    }

    // ------------------------------------------------------------------ límite

    @Test
    @DisplayName(
            "límite · deudas vivas en BOB y USD: montoQueLaLevanta presente y null, moneda null, porMoneda una por moneda (nullConVariasMonedas)")
    void variasMonedas() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID e1 = expediente(usuario);
        UUID e2 = expediente(usuario);
        fixturaDeDeudor.deuda(e1, "450.00", Moneda.BOB, "VIGENTE");
        fixturaDeDeudor.deuda(e2, "30.00", Moneda.USD, "VIGENTE");
        restringir(usuario, e1, Dinero.de("450.00", Moneda.BOB));

        JsonNode cuerpo = respuestaDelProductor(usuario);

        assertThat(violacionesDelEsquema(cuerpo)).isEmpty();
        // Presente y null, no ausente: el campo sigue en `required` (98.1.3) y el consumidor distingue
        // «null = varias monedas» de «falta el campo = respuesta rota».
        assertThat(cuerpo.has("montoQueLaLevanta")).isTrue();
        assertThat(cuerpo.get("montoQueLaLevanta").isNull()).isTrue();
        assertComoElEjemplo(cuerpo, "nullConVariasMonedas");
    }

    @Test
    @DisplayName(
            "límite · sin restricción vigente (aunque haya deuda): \"0.00\", moneda null, porMoneda vacío (sinRestriccion)")
    void sinRestriccion() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID e1 = expediente(usuario);
        fixturaDeDeudor.deuda(e1, "450.00", Moneda.BOB, "VIGENTE");

        JsonNode cuerpo = respuestaDelProductor(usuario);

        assertThat(violacionesDelEsquema(cuerpo)).isEmpty();
        assertComoElEjemplo(cuerpo, "sinRestriccion");
        assertThat(cuerpo.get("nivel").isNull()).isTrue();
    }

    @Test
    @DisplayName("límite · restringido sin deuda viva (la deuda ya se pagó): vigente con \"0.00\", nunca null")
    void restringidoSinDeudaViva() throws Exception {
        UUID usuario = fixtura.usuario();
        UUID e1 = expediente(usuario);
        fixturaDeDeudor.deuda(e1, "450.00", Moneda.BOB, "PAGADA");
        restringir(usuario, e1, Dinero.de("450.00", Moneda.BOB));

        JsonNode cuerpo = respuestaDelProductor(usuario);

        assertThat(violacionesDelEsquema(cuerpo)).isEmpty();
        assertThat(cuerpo.get("vigente").asBoolean()).isTrue();
        assertThat(cuerpo.get("montoQueLaLevanta").asText()).isEqualTo("0.00");
        assertThat(cuerpo.get("moneda").isNull()).isTrue();
        assertThat(cuerpo.get("porMoneda")).isEmpty();
    }

    // ------------------------------------------------------------------ inválido

    @Test
    @DisplayName(
            "inválido · el productor nunca emite lo que el consumidor trata como incoherente (null con vigente=false) ni un monto ilegible")
    void nuncaEmiteLosInvalidosDelPacto() throws Exception {
        // Los cuatro estados que el productor puede dar, contra la base real.
        UUID libre = fixtura.usuario();
        UUID e0 = expediente(libre);
        fixturaDeDeudor.deuda(e0, "30.00", Moneda.USD, "VIGENTE");

        UUID libreSinNada = fixtura.usuario();

        UUID mixto = fixtura.usuario();
        UUID e1 = expediente(mixto);
        UUID e2 = expediente(mixto);
        fixturaDeDeudor.deuda(e1, "450.00", Moneda.BOB, "VIGENTE");
        fixturaDeDeudor.deuda(e2, "30.00", Moneda.USD, "VIGENTE");
        restringir(mixto, e1, Dinero.de("450.00", Moneda.BOB));

        UUID usd = fixtura.usuario();
        UUID e3 = expediente(usd);
        fixturaDeDeudor.deuda(e3, "30.00", Moneda.USD, "VIGENTE");
        restringir(usd, e3, Dinero.de("30.00", Moneda.USD));

        Pattern monto = Pattern.compile(patronDelMonto());
        for (UUID usuario : List.of(libre, libreSinNada, mixto, usd)) {
            JsonNode cuerpo = respuestaDelProductor(usuario);
            assertThat(violacionesDelEsquema(cuerpo))
                    .as("esquema de %s", cuerpo)
                    .isEmpty();
            JsonNode m = cuerpo.get("montoQueLaLevanta");
            // Varias monedas ⇔ null: ni una suma de monedas distintas ni un "0.00" que oculte la deuda.
            assertThat(m.isNull())
                    .as("null si y solo si hay más de una moneda: %s", cuerpo)
                    .isEqualTo(cuerpo.get("porMoneda").size() > 1);
            // nullSinVigenteNiDeudas: null solo existe con una restricción vigente y deuda en más de una moneda.
            if (m.isNull()) {
                assertThat(cuerpo.get("vigente").asBoolean())
                        .as("null con vigente=false: %s", cuerpo)
                        .isTrue();
                assertThat(cuerpo.get("porMoneda").size())
                        .as("null sin varias monedas: %s", cuerpo)
                        .isGreaterThan(1);
            } else {
                // montoIlegible: siempre un decimal con dos cifras.
                assertThat(monto.matcher(m.asText()).matches())
                        .as("monto ilegible: %s", cuerpo)
                        .isTrue();
            }
            // Nunca una suma de monedas distintas: si hay monto, es el de la única moneda de porMoneda.
            if (!m.isNull() && cuerpo.get("porMoneda").size() == 1) {
                assertThat(m.asText())
                        .isEqualTo(cuerpo.get("porMoneda").get(0).get("monto").asText());
            }
        }
    }

    @Test
    @DisplayName(
            "pacto · los ejemplos válidos del consumidor cumplen el esquema publicado; el monto ilegible no (el validador muerde)")
    void elPactoYElEsquemaDicenLoMismo() {
        for (String valido : List.of("conMontoUnaMoneda", "nullConVariasMonedas", "sinRestriccion")) {
            assertThat(violacionesDelEsquema(ejemplo(valido))).as(valido).isEmpty();
        }
        assertThat(violacionesDelEsquema(ejemplo("montoIlegible"))).isNotEmpty();
        // El ejemplo 1.4 (sin moneda ni porMoneda) ya no es una respuesta válida del productor 1.5.x.
        assertThat(violacionesDelEsquema(ejemplo("anterior14SinCamposNuevos"))).isNotEmpty();
        // Y el pacto declara los mismos requeridos que el esquema publicado.
        Set<String> requeridosDelPacto = new TreeSet<>();
        pacto.path("esquema").path("required").forEach(c -> requeridosDelPacto.add(c.asText()));
        assertThat(requeridosDelPacto).isEqualTo(new TreeSet<>(requeridos()));
    }

    // ------------------------------------------------------------------ armado

    /** El productor tal como responde: caso de uso real, controlador real, Jackson con la configuración de Spring. */
    private JsonNode respuestaDelProductor(UUID usuario) throws Exception {
        SesionDeLaPeticion sesion = mock(SesionDeLaPeticion.class);
        ContextoSesion contexto = contextoDe(usuario);
        when(sesion.actual()).thenReturn(contexto);
        when(sesion.permisos()).thenReturn(Set.of("PARTICIPANTE"));
        var controlador = new CobranzaController(null, consulta, sesion);
        var respuesta = transaccion.execute(t -> controlador.consultarRestriccion(usuario));
        assertThat(respuesta.getStatusCode().value()).isEqualTo(200);
        return JSON.readTree(JSON.writeValueAsString(respuesta.getBody()));
    }

    private void assertComoElEjemplo(JsonNode cuerpo, String nombre) {
        JsonNode esperado = ejemplo(nombre);
        for (String campo : LEIDOS_POR_EL_CONSUMIDOR) {
            assertThat(cuerpo.has(campo)).as("%s trae %s", nombre, campo).isTrue();
            assertThat(cuerpo.get(campo)).as("%s.%s", nombre, campo).isEqualTo(esperado.get(campo));
        }
    }

    private static JsonNode ejemplo(String nombre) {
        JsonNode e = pacto.path("ejemplos").path(nombre);
        assertThat(e.isObject()).as("el pacto trae el ejemplo " + nombre).isTrue();
        return e;
    }

    @SuppressWarnings("unchecked")
    private static List<String> requeridos() {
        return (List<String>) esquema.get("required");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> propiedad(String nombre) {
        return (Map<String, Object>) ((Map<String, Object>) esquema.get("properties")).get(nombre);
    }

    private static String patronDelMonto() {
        return (String) propiedad("montoQueLaLevanta").get("pattern");
    }

    /** Lo que el esquema publicado exige de {@code RestriccionVigente}, sin una librería de esquemas nueva. */
    @SuppressWarnings("unchecked")
    private static List<String> violacionesDelEsquema(JsonNode cuerpo) {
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

    private UUID expediente(UUID usuario) {
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var escenario = fixtura.escenario(usuario);
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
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
                        gestor))
                .expedienteId();
    }

    private void restringir(UUID usuario, UUID expediente, Dinero adeudado) {
        gestion.restringir(
                dslFixtura,
                usuario,
                expediente,
                "Deuda sin regularizar",
                "LIMITADO",
                adeudado,
                OffsetDateTime.now().minusDays(1),
                null);
    }
}
