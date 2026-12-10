package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H3.S7.M3 · la mitad CONSUMIDORA de los pactos {@code transparencia-aportes-puntualidad-del-grupo} y
 * {@code transparencia-garantia-atrasos-del-grupo}: el adaptador REAL contra dos servidores HTTP de verdad que responden los
 * ejemplos de los pactos, en tres niveles (correcto, limite, invalido) mas la caida de cada dueno. Todo lo que no es una
 * respuesta valida es VACIO: «Grupo perfecto» no se otorga ni se descarta. Las mitades productoras estan en
 * {@code PuntualidadDelGrupoPactoWebTest} (aportes) y {@code AtrasosDelGrupoPactoWebTest} (garantia). No cubre el proceso
 * real de aportes ni el de garantia: dobles declarados (regla 65).
 */
class PeriodosDelCicloPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-transparencia");
    private static final UUID CON_DATOS = UUID.fromString("f7400000-0000-4000-8000-000000000001");
    private static final UUID SIN_DATOS = UUID.fromString("f7400000-0000-4000-8000-000000000002");
    private static final UUID PARTICIPANTE_1 = UUID.fromString("f7400000-0000-4000-8000-0000000000a1");
    private static final UUID PARTICIPANTE_2 = UUID.fromString("f7400000-0000-4000-8000-0000000000a2");
    private static final String PUNTUALIDAD = "transparencia-aportes-puntualidad-del-grupo";
    private static final String ATRASOS = "transparencia-garantia-atrasos-del-grupo";

    /** Un dueno doblado: lo que responde, cuanto tarda y lo que vio llegar. */
    private static final class Duenio {
        HttpServer servidor;
        volatile int estado = 200;
        volatile String cuerpo = "{}";
        volatile long demoraMs = 0;
        final AtomicReference<String> autorizacion = new AtomicReference<>();
        final AtomicReference<String> ruta = new AtomicReference<>();
        final AtomicInteger peticiones = new AtomicInteger();

        void arrancar() throws IOException {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.createContext("/", intercambio -> {
                peticiones.incrementAndGet();
                autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
                ruta.set(intercambio.getRequestURI().getRawPath());
                try {
                    Thread.sleep(demoraMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
                if (bytes.length > 0) {
                    intercambio.getResponseBody().write(bytes);
                }
                intercambio.close();
            });
            servidor.start();
        }

        String url() {
            return "http://127.0.0.1:" + servidor.getAddress().getPort();
        }

        void apagar() {
            if (servidor != null) {
                servidor.stop(0);
                servidor = null;
            }
        }
    }

    private final Duenio aportes = new Duenio();
    private final Duenio garantia = new Duenio();

    @AfterEach
    void apagar() {
        aportes.apagar();
        garantia.apagar();
    }

    private static String ejemplo(String pacto, String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + pacto + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto " + pacto + " existe").isNotNull();
        JsonNode raiz = JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
        for (JsonNode i : raiz.path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto " + pacto + " no tiene " + interaccion);
    }

    private PeriodosDelCicloPorHttp adaptador(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        aportes.apagar();
        garantia.apagar();
        aportes.arrancar();
        garantia.arrancar();
        return construir(credencial, circuito);
    }

    private PeriodosDelCicloPorHttp construir(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new PeriodosDelCicloPorHttp(
                RestClient.builder().requestFactory(fabrica), aportes.url(), garantia.url(), circuito, credencial);
    }

    private void conLosEjemplosDelPacto() throws IOException {
        aportes.cuerpo = ejemplo(PUNTUALIDAD, "con-datos");
        garantia.cuerpo = ejemplo(ATRASOS, "con-datos");
    }

    @Test
    @DisplayName(
            "CORRECTO · los ejemplos de los dos pactos: la cuota tardia a favor de la persona es ATRASO_RECUPERADO, "
                    + "el otro participante es todo PUNTUAL, el ciclo esta resuelto y va la identidad de servicio")
    void correcto() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        conLosEjemplosDelPacto();

        var ciclo = a.de(CON_DATOS, 1).orElseThrow();

        assertThat(ciclo.cerrado()).isTrue();
        assertThat(ciclo.periodosPorPersona())
                .containsEntry(PARTICIPANTE_1, List.of(Periodo.PUNTUAL, Periodo.ATRASO_RECUPERADO))
                .containsEntry(PARTICIPANTE_2, List.of(Periodo.PUNTUAL, Periodo.PUNTUAL))
                .hasSize(2);
        assertThat(aportes.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        assertThat(garantia.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        assertThat(aportes.ruta.get()).isEqualTo("/aportes/grupos/" + CON_DATOS + "/puntualidad-por-participante");
        assertThat(garantia.ruta.get()).isEqualTo("/incumplimientos/grupos/" + CON_DATOS + "/atrasos");
    }

    @Test
    @DisplayName(
            "LIMITE · cada resolucion del expediente se traduce (EN_PROCESO, FIRME, CERRADO_CON_ATRASO) y una cuota "
                    + "tardia SIN expediente es ATRASO_FIRME (supuesto T1)")
    void traduccionDeLasResoluciones() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        String b2 = "f7400000-0000-4000-8000-0000000000b2";
        aportes.cuerpo = ejemplo(PUNTUALIDAD, "con-datos");
        for (var caso : List.of(
                new String[] {"EN_PROCESO", "ATRASO_EN_PROCESO"},
                new String[] {"FIRME", "ATRASO_FIRME"},
                new String[] {"CERRADO_CON_ATRASO", "ATRASO_FIRME"},
                new String[] {"A_FAVOR_DE_LA_PERSONA", "ATRASO_RECUPERADO"})) {
            garantia.cuerpo = ejemplo(ATRASOS, "con-datos")
                    .replace(
                            "{\"obligacionId\":\"" + b2 + "\",\"resolucion\":\"A_FAVOR_DE_LA_PERSONA\"}",
                            "{\"obligacionId\":\"" + b2 + "\",\"resolucion\":\"" + caso[0] + "\"}");
            assertThat(a.de(CON_DATOS, 1).orElseThrow().periodosPorPersona().get(PARTICIPANTE_1))
                    .as(caso[0])
                    .containsExactly(Periodo.PUNTUAL, Periodo.valueOf(caso[1]));
        }
        garantia.cuerpo = ejemplo(ATRASOS, "con-datos")
                .replace("f7400000-0000-4000-8000-0000000000b2", "f7400000-0000-4000-8000-0000000000e9");
        assertThat(a.de(CON_DATOS, 1).orElseThrow().periodosPorPersona().get(PARTICIPANTE_1))
                .as("sin expediente")
                .containsExactly(Periodo.PUNTUAL, Periodo.ATRASO_FIRME);
    }

    @Test
    @DisplayName("LIMITE · un grupo sin cuotas ni expedientes es una respuesta valida (ciclo sin personas); un ciclo "
            + "que no es el 1 se responde «no cerrado» sin llamar a nadie")
    void limite() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        aportes.cuerpo = ejemplo(PUNTUALIDAD, "sin-datos");
        garantia.cuerpo = ejemplo(ATRASOS, "sin-datos");

        var vacio = a.de(SIN_DATOS, 1).orElseThrow();

        assertThat(vacio.periodosPorPersona()).isEmpty();
        assertThat(vacio.cerrado()).isTrue();
        int antes = aportes.peticiones.get() + garantia.peticiones.get();
        var otroCiclo = a.de(SIN_DATOS, 2).orElseThrow();
        assertThat(otroCiclo.cerrado()).isFalse();
        assertThat(aportes.peticiones.get() + garantia.peticiones.get()).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "INVALIDO · 403, 404, 500, JSON roto, otro grupo, valores fuera del contrato o participante repetido → vacio")
    void invalidos() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        String puntualidad = ejemplo(PUNTUALIDAD, "con-datos");
        String atrasos = ejemplo(ATRASOS, "con-datos");
        garantia.cuerpo = atrasos;

        for (int estado : new int[] {403, 404, 500}) {
            aportes.estado = estado;
            aportes.cuerpo = "{}";
            assertThat(a.de(CON_DATOS, 1)).as("aportes " + estado).isEmpty();
        }
        aportes.estado = 200;
        for (String malo : List.of(
                "no es json",
                "{}",
                puntualidad.replace("f7400000-0000-4000-8000-000000000001", "f7400000-0000-4000-8000-0000000000ff"),
                puntualidad.replace("\"resueltas\":true", "\"resueltas\":\"si\""),
                puntualidad.replace("\"puntual\":true", "\"puntual\":\"true\""),
                puntualidad.replace("2026-01-31", "ayer"),
                puntualidad.replace(
                        "\"participanteId\":\"f7400000-0000-4000-8000-0000000000a2\"",
                        "\"participanteId\":\"f7400000-0000-4000-8000-0000000000a1\""),
                puntualidad.replace(
                        "\"obligacionId\":\"f7400000-0000-4000-8000-0000000000b1\"", "\"obligacionId\":\"x\""))) {
            aportes.cuerpo = malo;
            assertThat(a.de(CON_DATOS, 1)).as(malo).isEmpty();
        }

        aportes.cuerpo = puntualidad;
        for (int estado : new int[] {403, 500}) {
            garantia.estado = estado;
            garantia.cuerpo = "{}";
            assertThat(a.de(CON_DATOS, 1)).as("garantia " + estado).isEmpty();
        }
        garantia.estado = 200;
        for (String malo : List.of(
                "no es json",
                "{}",
                atrasos.replace("f7400000-0000-4000-8000-000000000001", "f7400000-0000-4000-8000-0000000000ff"),
                atrasos.replace("\"FIRME\"", "\"LO_QUE_SEA\""),
                atrasos.replace("\"EN_PROCESO\"", "5"),
                atrasos.replace(
                        "\"obligacionId\":\"f7400000-0000-4000-8000-0000000000b5\"", "\"obligacionId\":\"x\""))) {
            garantia.cuerpo = malo;
            assertThat(a.de(CON_DATOS, 1)).as(malo).isEmpty();
        }
    }

    @Test
    @DisplayName("INVALIDO · sin credencial no se llama a nadie; un dueno lento (mas que el timeout) → vacio")
    void sinCredencialYLento() throws Exception {
        var sin = adaptador(CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision());
        conLosEjemplosDelPacto();
        assertThat(sin.de(CON_DATOS, 1)).isEmpty();
        assertThat(aportes.peticiones.get() + garantia.peticiones.get()).isZero();

        var a = construir(SERVICIO, ConfiguracionDeCircuito.porOmision());
        aportes.demoraMs = 1500;
        assertThat(a.de(CON_DATOS, 1)).as("aportes lento").isEmpty();
        aportes.demoraMs = 0;
        garantia.demoraMs = 1500;
        assertThat(a.de(CON_DATOS, 1)).as("garantia lento").isEmpty();
    }

    @Test
    @DisplayName("CAIDA · con aportes apagado → vacio y tras la ventana su circuito abre; con garantia apagado tambien")
    void caida() throws Exception {
        var a = adaptador(SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        conLosEjemplosDelPacto();
        assertThat(a.de(CON_DATOS, 1)).isPresent();

        garantia.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_DATOS, 1))
                    .as("llamada %s con garantia apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDeGarantia()).isEqualTo(OPEN);

        aportes.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_DATOS, 1))
                    .as("llamada %s con aportes apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDeAportes()).isEqualTo(OPEN);
    }
}
