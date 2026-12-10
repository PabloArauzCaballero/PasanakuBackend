package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10) · la mitad CONSUMIDORA de los tres pactos
 * {@code garantia-aportes-aportado-del-grupo}, {@code garantia-entregas-recibido-del-grupo} y
 * {@code garantia-nucleo-financiero-masa-del-grupo}: el adaptador REAL contra tres servidores locales (los ejemplos de
 * los pactos como cuerpo) y un dueno caido, en tres niveles. La mitad productora la prueban
 * {@code AportadoDelGrupoPactoWebTest}, {@code RecibidoDelGrupoPactoWebTest} y {@code MasaDelGrupoPactoWebTest}.
 */
class CifrasDeLosDuenosPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID GRUPO = UUID.fromString("f6700000-0000-4000-8000-000000000001");
    private static final UUID P1 = UUID.fromString("f6700000-0000-4000-8000-0000000000a1");
    private static final UUID P2 = UUID.fromString("f6700000-0000-4000-8000-0000000000a2");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-garantia");

    private DependidoDeEnsayo aportes;
    private DependidoDeEnsayo entregas;
    private DependidoDeEnsayo mayor;

    @AfterEach
    void apagar() {
        for (var d : new DependidoDeEnsayo[] {aportes, entregas, mayor}) {
            if (d != null) {
                d.close();
            }
        }
    }

    /** El ejemplo de una interaccion del pacto, tal cual lo publica el productor. */
    private static String ejemplo(String pacto, String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + pacto + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto " + pacto + " existe").isNotNull();
        var arbol = JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
        for (var i : arbol.path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return JSON.writeValueAsString(i.at("/respuesta/ejemplo"));
            }
        }
        throw new IllegalStateException("el pacto " + pacto + " no tiene " + interaccion);
    }

    private CifrasDeLosDuenosPorHttp contra(String a, String e, String m) {
        return contra(a, e, m, SERVICIO, 10);
    }

    private CifrasDeLosDuenosPorHttp contra(
            String a, String e, String m, CredencialDeServicio credencial, int ventana) {
        aportes = new DependidoDeEnsayo().responder(200, a);
        entregas = new DependidoDeEnsayo().responder(200, e);
        mayor = new DependidoDeEnsayo().responder(200, m);
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new CifrasDeLosDuenosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                aportes.urlBase(),
                entregas.urlBase(),
                mayor.urlBase(),
                new ConfiguracionDeCircuito(ventana, 50, Duration.ofMillis(400), 3),
                credencial);
    }

    private static final String APORTADO_OK = "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":["
            + "{\"moneda\":\"BOB\",\"total\":\"4000.00\",\"porParticipante\":["
            + "{\"participanteId\":\"" + P1 + "\",\"aportado\":\"2000.00\"},"
            + "{\"participanteId\":\"" + P2 + "\",\"aportado\":\"2000.00\"}]}]}";
    private static final String RECIBIDO_OK = "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":["
            + "{\"moneda\":\"BOB\",\"total\":\"3900.00\",\"porParticipante\":["
            + "{\"participanteId\":\"" + P1 + "\",\"recibido\":\"3900.00\"}]}]}";
    private static final String MASA_OK =
            "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"masa\":\"6000.00\"}]}";

    private static final String MASA_CERO =
            "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"masa\":\"0.00\"}]}";

    @Test
    @DisplayName("CORRECTO · los ejemplos de los tres pactos: posicion = aportado - recibido por participante")
    void correctoConLosEjemplosDeLosPactos() throws Exception {
        var adaptador = contra(
                ejemplo("garantia-aportes-aportado-del-grupo", "con-datos"),
                ejemplo("garantia-entregas-recibido-del-grupo", "con-datos"),
                ejemplo("garantia-nucleo-financiero-masa-del-grupo", "con-datos"));

        var cifras = adaptador.de(GRUPO).orElseThrow();

        assertThat(cifras.totalAportado()).isEqualTo(Dinero.de("4000.00", Moneda.BOB));
        assertThat(cifras.totalEntregado()).isEqualTo(Dinero.de("3900.00", Moneda.BOB));
        assertThat(cifras.masaDisponible()).isEqualTo(Dinero.de("6000.00", Moneda.BOB));
        assertThat(cifras.posiciones()).hasSize(2);
        var p1 = cifras.posiciones().stream()
                .filter(p -> p.participanteId().equals(P1))
                .findFirst()
                .orElseThrow();
        var p2 = cifras.posiciones().stream()
                .filter(p -> p.participanteId().equals(P2))
                .findFirst()
                .orElseThrow();
        assertThat(p1.neta()).isEqualTo(Dinero.de("-1900.00", Moneda.BOB)); // cobro 3900 y aporto 2000: debe 1900
        assertThat(p2.neta()).isEqualTo(Dinero.de("2000.00", Moneda.BOB)); // nunca cobro: le deben 2000
        assertThat(aportes.peticionesRecibidas()).isEqualTo(1);
        assertThat(entregas.peticionesRecibidas()).isEqualTo(1);
        assertThat(mayor.peticionesRecibidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("LIMITE · un grupo sin actividad con la masa en cero es una respuesta valida (cero no es caido)")
    void limiteSinActividad() throws Exception {
        // los ejemplos «sin-datos» de los pactos son del grupo ...0002: se sirven con el grupo preguntado
        var vacio = "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":[]}";
        var adaptador = contra(vacio, vacio, MASA_CERO);

        var cifras = adaptador.de(GRUPO).orElseThrow();

        assertThat(cifras.posiciones()).isEmpty();
        assertThat(cifras.totalAportado()).isEqualTo(Dinero.de("0.00", Moneda.BOB));
        assertThat(cifras.masaDisponible()).isEqualTo(Dinero.de("0.00", Moneda.BOB));
    }

    @Test
    @DisplayName("LIMITE · un participante que solo aporto o solo cobro entra con cero del otro lado")
    void limiteUnSoloLado() {
        var soloEntrega = "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":[{\"moneda\":\"BOB\",\"total\":\"500.00\","
                + "\"porParticipante\":[{\"participanteId\":\""
                + UUID.fromString("f6700000-0000-4000-8000-0000000000a3")
                + "\",\"recibido\":\"500.00\"}]}]}";
        var cifras = contra(APORTADO_OK, soloEntrega, MASA_OK).de(GRUPO).orElseThrow();

        assertThat(cifras.posiciones()).hasSize(3);
        assertThat(cifras.totalEntregado()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
    }

    @Test
    @DisplayName(
            "INVALIDO · otro grupo, total que no suma, participante repetido, negativo, moneda mixta o sin masa: vacio")
    void respuestasIncoherentes() {
        var otroGrupo = APORTADO_OK.replace(GRUPO.toString(), UUID.randomUUID().toString());
        var noSuma = APORTADO_OK.replace("\"total\":\"4000.00\"", "\"total\":\"4001.00\"");
        var repetido = APORTADO_OK.replace(P2.toString(), P1.toString());
        var negativo = APORTADO_OK
                .replace("2000.00\"}]}", "-2000.00\"}]}")
                .replace("\"total\":\"4000.00\"", "\"total\":\"0.00\"");
        var sinDecimales = APORTADO_OK.replace("\"2000.00\"", "\"2000\"");
        var dosMonedas = APORTADO_OK.replace(
                "]}]}",
                "]},{\"moneda\":\"USD\",\"total\":\"10.00\",\"porParticipante\":[" + "{\"participanteId\":\"" + P1
                        + "\",\"aportado\":\"10.00\"}]}]}");
        for (var malo :
                new String[] {otroGrupo, noSuma, repetido, negativo, sinDecimales, dosMonedas, "no es json", "{}"}) {
            apagar();
            assertThat(contra(malo, RECIBIDO_OK, MASA_OK).de(GRUPO)).as(malo).isEmpty();
        }
        apagar();
        var sinMasaEnBob = "{\"grupoId\":\"" + GRUPO + "\",\"porMoneda\":[]}";
        assertThat(contra(APORTADO_OK, RECIBIDO_OK, sinMasaEnBob).de(GRUPO)).isEmpty();
        apagar();
        var masaNegativa = MASA_OK.replace("6000.00", "-1.00");
        assertThat(contra(APORTADO_OK, RECIBIDO_OK, masaNegativa).de(GRUPO)).isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · sin credencial de servicio no sale ninguna peticion")
    void sinCredencial() {
        var adaptador = contra(APORTADO_OK, RECIBIDO_OK, MASA_OK, () -> java.util.Optional.empty(), 10);

        assertThat(adaptador.de(GRUPO)).isEmpty();
        assertThat(aportes.peticionesRecibidas()).isZero();
    }

    @Test
    @DisplayName("INVALIDO · con CADA dueno caido el resultado es vacio; un 404 o un 5xx de uno no se lee como cero")
    void cadaDuenoCaido() {
        for (int caido = 0; caido < 3; caido++) {
            apagar();
            var adaptador = contra(APORTADO_OK, RECIBIDO_OK, MASA_OK);
            new DependidoDeEnsayo[] {aportes, entregas, mayor}[caido].caer();

            assertThat(adaptador.de(GRUPO)).as("dueno %s caido", caido).isEmpty();
        }
        apagar();
        var conMayor500 = contra(APORTADO_OK, RECIBIDO_OK, MASA_OK);
        mayor.responder(500, "{}");
        assertThat(conMayor500.de(GRUPO)).isEmpty();
        apagar();
        var conEntregas404 = contra(APORTADO_OK, RECIBIDO_OK, MASA_OK);
        entregas.responder(404, "{}");
        assertThat(conEntregas404.de(GRUPO)).isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · un dueno lento (timeout) y un dueno que cae abren su circuito, sin esperar mas la red")
    void circuitoPorDueno() {
        var adaptador = contra(APORTADO_OK, RECIBIDO_OK, MASA_OK, SERVICIO, 4);
        mayor.caer();
        for (int i = 0; i < 4; i++) {
            assertThat(adaptador.de(GRUPO)).isEmpty();
        }
        assertThat(adaptador.estadoDelCircuitoDelMayor()).isEqualTo(OPEN);
        assertThat(adaptador.estadoDelCircuitoDeAportes()).isEqualTo(CLOSED);
        assertThat(adaptador.estadoDelCircuitoDeEntregas()).isEqualTo(CLOSED);

        mayor.levantar();
        assertThat(adaptador.de(GRUPO))
                .as("abierto: no llama aunque el mayor ya volvio")
                .isEmpty();
    }
}
