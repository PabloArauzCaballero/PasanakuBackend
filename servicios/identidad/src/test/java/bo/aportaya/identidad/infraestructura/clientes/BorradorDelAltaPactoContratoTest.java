package bo.aportaya.identidad.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsumoDelCodigoDeCorreo;
import bo.aportaya.identidad.dominio.BorradorOnboardingDatos;
import bo.aportaya.identidad.dominio.ResultadoConfirmacionCorreo;
import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio.UsuarioIncompleto;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.yaml.snakeyaml.Yaml;

/**
 * H4.S3.M4 (AMB-F5, opcion a) · «Continuar mi registro» del lado de identidad, contra el pacto
 * {@code contratos/pactos/identidad-kyc-borrador-del-alta.json}. La confirmacion del codigo de correo
 * ({@link ConfirmarVerificacionCorreo}) con el cliente REAL ({@link KycPorHttp}) contra un servidor HTTP del JDK que
 * responde lo que dice el pacto: la app recibe el borrador en la misma respuesta de siempre. Y el pacto comparado con
 * el {@code kyc.yaml} REAL (solo lectura). Lo que NO esta cubierto: el proceso real de kyc respondiendo (H4.S3.M6).
 *
 * <p>Tres niveles: correcto (el borrador que kyc guardo vuelve con la confirmacion), limite (kyc no tiene nada: la
 * cuenta incompleta vuelve con lo de identidad y sin documento) e invalido (kyc con 500, cuerpo ilegible o caido: la
 * confirmacion vale igual, sin un 500 hacia la app).
 */
class BorradorDelAltaPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/identidad-kyc-borrador-del-alta.json";

    private record Visto(String metodo, String ruta, String autorizacion, String cuerpo) {}

    private HttpServer kyc;
    private JsonNode pacto;
    private final List<Visto> vistos = new CopyOnWriteArrayList<>();
    private volatile int estadoForzado = -1;
    private volatile String cuerpoForzado;

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro " + PACTO);
        }
        return p;
    }

    @BeforeEach
    void levantar() throws IOException {
        pacto = JSON.readTree(Files.readString(raiz().resolve(PACTO), StandardCharsets.UTF_8));
        kyc = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        kyc.createContext("/", this::atender);
        kyc.start();
    }

    @AfterEach
    void bajar() {
        kyc.stop(0);
    }

    /** Responde la interaccion del pacto cuyo correo coincide con el del pedido. */
    private void atender(HttpExchange e) throws IOException {
        String cuerpoPedido = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        vistos.add(new Visto(
                e.getRequestMethod(),
                e.getRequestURI().getPath(),
                e.getRequestHeaders().getFirst("Authorization"),
                cuerpoPedido));
        int estado = 599;
        String cuerpo = "{}";
        String correo = JSON.readTree(cuerpoPedido).path("correo").asText();
        for (JsonNode i : pacto.path("interacciones")) {
            JsonNode p = i.path("peticion");
            if (p.path("metodo").asText().equals(e.getRequestMethod())
                    && p.path("ruta").asText().equals(e.getRequestURI().getPath())
                    && p.at("/ejemplo/correo").asText().equals(correo)) {
                estado = i.at("/respuesta/estado").asInt();
                cuerpo = i.at("/respuesta/ejemplo").toString();
            }
        }
        if (estadoForzado > 0) {
            estado = estadoForzado;
            cuerpo = cuerpoForzado;
        }
        byte[] raw = cuerpo.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().add("Content-Type", "application/json");
        e.sendResponseHeaders(estado, raw.length == 0 ? -1 : raw.length);
        if (raw.length > 0) {
            e.getResponseBody().write(raw);
        }
        e.close();
    }

    private KycPorHttp cliente(String url) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(500));
        fabrica.setReadTimeout(Duration.ofSeconds(2));
        return new KycPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                ConfiguracionDeCircuito.porOmision(),
                new EmisorParaKyc(new EmisorDeAcceso("", "")));
    }

    private KycPorHttp cliente() {
        return cliente("http://127.0.0.1:" + kyc.getAddress().getPort());
    }

    /** Confirmar el codigo: el consumo del codigo se dobla; lo que se prueba es lo que viene despues. */
    private static ResultadoConfirmacionCorreo confirmar(
            JsonNode peticion, Optional<UsuarioIncompleto> incompleto, KycPorHttp kyc) {
        var consumo = mock(ConsumoDelCodigoDeCorreo.class);
        when(consumo.ejecutar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio.Confirmacion(
                        incompleto, false));
        return new ConfirmarVerificacionCorreo(consumo, kyc)
                .ejecutar(UUID.randomUUID(), peticion.path("correo").asText(), "123456", "ip", "ua", null);
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private static Optional<UsuarioIncompleto> incompleta(JsonNode peticion) {
        return Optional.of(new UsuarioIncompleto(
                UUID.fromString(peticion.path("usuarioId").asText()),
                "+59172222222",
                "Incompleta",
                "Sintetica",
                LocalDate.of(1995, 1, 1)));
    }

    @Test
    @DisplayName(
            "pacto · correcto: Continuar mi registro, la confirmacion del correo devuelve el borrador que kyc guardo,"
                    + " pedido con la credencial de servicio y el correo en el cuerpo")
    void continuarMiRegistro() {
        JsonNode i = interaccion("borrador-y-documento");
        JsonNode peticion = i.at("/peticion/ejemplo");
        JsonNode esperado = i.at("/respuesta/ejemplo/borrador");

        ResultadoConfirmacionCorreo r = confirmar(peticion, incompleta(peticion), cliente());

        assertThat(r.verificada()).isTrue();
        assertThat(r.onboardingIncompleto()).isTrue();
        BorradorOnboardingDatos b = r.borrador();
        assertThat(b.correo()).isEqualTo(esperado.path("correo").asText());
        assertThat(b.nombres()).isEqualTo(esperado.path("nombres").asText());
        assertThat(b.apellidos()).isEqualTo(esperado.path("apellidos").asText());
        assertThat(b.fechaNacimiento())
                .hasToString(esperado.path("fechaNacimiento").asText());
        assertThat(b.tipoDocumento()).isEqualTo(esperado.path("tipoDocumento").asText());
        assertThat(b.fechaExpiracion())
                .hasToString(esperado.path("fechaExpiracion").asText());
        assertThat(b.pasoPendiente()).isEqualTo(esperado.path("pasoPendiente").asText());

        assertThat(vistos).hasSize(1);
        Visto visto = vistos.get(0);
        assertThat(visto.metodo()).isEqualTo(i.at("/peticion/metodo").asText());
        assertThat(visto.ruta()).isEqualTo(i.at("/peticion/ruta").asText());
        assertThat(visto.autorizacion()).startsWith("Bearer ");
        assertThat(visto.cuerpo()).contains(peticion.path("correo").asText());
    }

    @Test
    @DisplayName(
            "pacto · limite: kyc no tiene nada guardado; la cuenta incompleta vuelve con lo de identidad y le falta"
                    + " el documento, y sin cuenta ni borrador no hay nada que retomar")
    void nadaGuardadoEnKyc() {
        JsonNode peticion = interaccion("nada-guardado").at("/peticion/ejemplo");
        var conCuenta = JSON.createObjectNode()
                .put("correo", peticion.path("correo").asText())
                .put("usuarioId", "f5000000-0000-4000-8000-000000000009");

        ResultadoConfirmacionCorreo r = confirmar(conCuenta, incompleta(conCuenta), cliente());
        assertThat(r.onboardingIncompleto()).isTrue();
        assertThat(r.borrador().nombres()).isEqualTo("Incompleta");
        assertThat(r.borrador().pasoPendiente()).isEqualTo("documento");

        ResultadoConfirmacionCorreo limpio = confirmar(peticion, Optional.empty(), cliente());
        assertThat(limpio.verificada()).isTrue();
        assertThat(limpio.onboardingIncompleto()).isFalse();
        assertThat(limpio.borrador()).isNull();
    }

    @Test
    @DisplayName("pacto · invalido: kyc con 500, cuerpo ilegible o caido; el correo queda confirmado y la cuenta"
            + " incompleta vuelve sin documento, nunca un 500 hacia la app")
    void kycNoResponde() throws IOException {
        JsonNode peticion = interaccion("borrador-y-documento").at("/peticion/ejemplo");
        for (var forzado : List.of(Map.entry(500, "{}"), Map.entry(200, "no-es-json"))) {
            estadoForzado = forzado.getKey();
            cuerpoForzado = forzado.getValue();
            ResultadoConfirmacionCorreo r = confirmar(peticion, incompleta(peticion), cliente());
            assertThat(r.verificada()).as("%s", forzado).isTrue();
            assertThat(r.borrador().pasoPendiente()).as("%s", forzado).isEqualTo("documento");
        }
        int puertoMuerto;
        try (var libre = new java.net.ServerSocket(0)) {
            puertoMuerto = libre.getLocalPort();
        }
        ResultadoConfirmacionCorreo caido =
                confirmar(peticion, incompleta(peticion), cliente("http://127.0.0.1:" + puertoMuerto));
        assertThat(caido.verificada()).isTrue();
        assertThat(caido.borrador().pasoPendiente()).isEqualTo("documento");
    }

    @Test
    @DisplayName("pacto · productor: kyc.yaml publica consultarBorradorDelAlta con exactamente los campos que el pacto"
            + " usa, y el registro de identidad los conoce a todos")
    @SuppressWarnings("unchecked")
    void elPactoEsElContratoDeKyc() throws IOException {
        Map<String, Object> spec;
        try (var entrada = Files.newInputStream(raiz().resolve("servicios/kyc/src/main/resources/openapi/kyc.yaml"))) {
            spec = new Yaml().load(entrada);
        }
        var rutas = (Map<String, Object>) spec.get("paths");
        var operacion = (Map<String, Object>) ((Map<String, Object>) rutas.get("/kyc/borradores/consulta")).get("post");
        assertThat(operacion.get("operationId")).isEqualTo("consultarBorradorDelAlta");
        var esquemas = (Map<String, Object>) ((Map<String, Object>) spec.get("components")).get("schemas");

        JsonNode respuesta = interaccion("borrador-y-documento").at("/respuesta/ejemplo");
        assertThat(propiedades(esquemas, "BorradorDelAlta")).containsAll(nombres(respuesta));
        assertThat(propiedades(esquemas, "BorradorOnboarding")).containsAll(nombres(respuesta.get("borrador")));
        assertThat(propiedades(esquemas, "DocumentoResumido")).containsAll(nombres(respuesta.get("documento")));
        assertThat(propiedades(esquemas, "ConsultaDeBorrador"))
                .containsAll(nombres(interaccion("borrador-y-documento").at("/peticion/ejemplo")));

        // Lo que kyc puede mandar en el borrador, identidad lo sabe leer: ningun campo se pierde en el camino.
        Set<String> deIdentidad = new HashSet<>();
        Arrays.stream(BorradorOnboardingDatos.class.getRecordComponents()).forEach(c -> deIdentidad.add(c.getName()));
        assertThat(deIdentidad).containsAll(propiedades(esquemas, "BorradorOnboarding"));
    }

    @SuppressWarnings("unchecked")
    private static Set<String> propiedades(Map<String, Object> esquemas, String nombre) {
        var esquema = (Map<String, Object>) esquemas.get(nombre);
        assertThat(esquema).as("esquema %s en kyc.yaml", nombre).isNotNull();
        return ((Map<String, Object>) esquema.get("properties")).keySet();
    }

    private static Set<String> nombres(JsonNode objeto) {
        Set<String> s = new HashSet<>();
        objeto.fieldNames().forEachRemaining(s::add);
        return s;
    }
}
