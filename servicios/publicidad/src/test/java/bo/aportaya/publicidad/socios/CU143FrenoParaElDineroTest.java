package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento.Respuesta;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosLiberadosKafka;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-PUB-35 · el freno de cumplimiento llega a quien mueve la plata del negocio (CU-143, CU-149). Datos SINTETICOS. */
class CU143FrenoParaElDineroTest extends BaseDeSocios {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final ConsumidorDeCribadosKafka resueltos =
            new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
    private final ConsumidorDeCribadosLiberadosKafka liberados =
            new ConsumidorDeCribadosLiberadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());

    private UUID socio;

    @BeforeEach
    void unNegocioQueVende() {
        socio = socioActivoConProducto();
    }

    private UUID resolver(String resultado) {
        UUID cribado = controlAnotado(socio);
        resueltos.procesar(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"%s\",\"resueltoPor\":\"%s\"}"
                        .formatted(cribado, socio, resultado, usuario()));
        return cribado;
    }

    private void liberar(UUID evento, UUID cribado) {
        liberados.procesar(
                evento,
                UUID.randomUUID(),
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"liberadoPor\":\"%s\"}"
                        .formatted(cribado, socio, usuario()));
    }

    /** Lo que salio por el outbox, por version: «frenado 1», «liberado 4»... */
    private List<String> avisos() {
        return fixtura.fetch(
                        """
                        SELECT tipo, payload ->> 'version' AS version FROM publicidad.evento_dominio
                         WHERE agregado_id = ? AND tipo IN ('publicidad.socio_frenado', 'publicidad.socio_liberado')
                         ORDER BY (payload ->> 'version')::bigint
                        """,
                        socio)
                .map(f -> f.get("tipo", String.class).substring("publicidad.socio_".length()) + " "
                        + f.get("version", String.class));
    }

    private static JsonNode leer(String json) {
        try {
            return JSON.readTree(json);
        } catch (java.io.IOException ilegible) {
            throw new java.io.UncheckedIOException(ilegible);
        }
    }

    private static double sinAplicar() {
        return metricas.get("aportaya.publicidad.freno.sin.aplicar").counter().count();
    }

    private bo.aportaya.publicidad.socios.dominio.Freno freno(UUID negocio) {
        return new CoincidenciasDeSocio(tx, new CoincidenciasRepositorio(), partes, frenoRepo, enCumplimiento, metricas)
                .freno(negocio, sesionDe(usuario()));
    }

    @Test
    @DisplayName(
            "evento duplicado: el freno avisa una vez al frenar y una al liberar la última coincidencia, con versión creciente y sin el motivo")
    void avisaUnaVez() {
        UUID conAcceso = vinculado(socio, "ADMIN");
        assertThat(freno(socio).frenado()).isFalse();
        assertThat(freno(socio).version()).isZero();
        resolver("DESCARTADA");
        assertThat(avisos()).isEmpty();
        UUID primera = resolver("CONFIRMADA");
        UUID segunda = resolver("CONFIRMADA");
        assertThat(avisos()).containsExactly("frenado 1");
        assertThat(cu145.representacion(socio, conAcceso, sesionDe(usuario())).frenado())
                .isTrue();
        liberar(UUID.randomUUID(), primera);
        assertThat(freno(socio).frenado()).as("queda la segunda").isTrue();
        UUID evento = UUID.randomUUID();
        liberar(evento, segunda);
        liberar(evento, segunda);
        assertThat(avisos()).containsExactly("frenado 1", "liberado 4");
        assertThat(freno(socio).frenado()).isFalse();
        assertThat(cu145.representacion(socio, conAcceso, sesionDe(usuario())).frenado())
                .isFalse();
        resolver("CONFIRMADA");
        assertThat(avisos()).containsExactly("frenado 1", "liberado 4", "frenado 5");
        assertThatThrownBy(() -> freno(UUID.randomUUID()))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName(
            "rechaza contestar «libre» si cumplimiento dice otra cosa o no contesta (503 AP-CU143-08); frenado no necesita preguntar")
    void libreSoloSiCumplimientoLoDice() {
        try {
            freno(socio);
            double antes = sinAplicar();
            for (Respuesta r : List.of(Respuesta.FRENADO, Respuesta.SIN_SABER)) {
                diceCumplimiento = r;
                assertThatThrownBy(() -> freno(socio)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                    assertThat(e.estado()).isEqualTo(503);
                    assertThat(e.codigo()).isEqualTo("AP-CU143-08");
                    assertThat(e.getMessage()).doesNotContainPattern("(?i)cumplimiento|lista|coincidencia|fren");
                });
            }
            assertThat(sinAplicar() - antes)
                    .as("cuenta el aviso que falta, no la falta de respuesta")
                    .isEqualTo(1);
            UUID confirmada = resolver("CONFIRMADA");
            assertThat(freno(socio).frenado()).isTrue();
            liberar(UUID.randomUUID(), confirmada);
            assertThatThrownBy(() -> freno(socio)).isInstanceOf(ErrorDeSocio.class);
            diceCumplimiento = Respuesta.LIBRE;
            assertThat(freno(socio).frenado())
                    .as("liberado en los dos lados, vuelve a dejar salir")
                    .isFalse();
        } finally {
            diceCumplimiento = Respuesta.LIBRE;
        }
    }

    @Test
    @DisplayName(
            "concurrencia: seis coincidencias confirmadas a la vez frenan una vez, y liberarlas a la vez libera una")
    void aLaVez() {
        var cribados = IntStream.range(0, 6)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> resolver("CONFIRMADA")))
                .toList()
                .stream()
                .map(CompletableFuture::join)
                .toList();
        assertThat(avisos()).containsExactly("frenado 1");
        cribados.stream()
                .map(c -> CompletableFuture.runAsync(() -> liberar(UUID.randomUUID(), c)))
                .toList()
                .forEach(CompletableFuture::join);
        assertThat(avisos()).containsExactly("frenado 1", "liberado 12");
    }

    @Test
    @DisplayName("cuadre con el pacto: el productor publica exactamente los campos que nucleo-financiero va a leer")
    void pacto() throws Exception {
        liberar(UUID.randomUUID(), resolver("CONFIRMADA"));
        for (String cual : List.of("frenado", "liberado")) {
            JsonNode pacto = leer(Files.readString(
                    raiz().resolve("contratos/pactos/publicidad-nucleo-financiero-socio-" + cual + ".json")));
            JsonNode publicado = leer(uno(
                    "SELECT payload FROM publicidad.evento_dominio WHERE agregado_id = ? AND tipo = '%s'"
                            .formatted(pacto.path("tipo").asText()),
                    socio));
            assertThat(publicado.fieldNames())
                    .toIterable()
                    .containsExactlyInAnyOrder("socioId", "version")
                    .containsExactlyInAnyOrderElementsOf(
                            () -> pacto.path("campos").fieldNames());
            assertThat(publicado.path("version").isIntegralNumber()).isTrue();
            assertThat(publicado.path("socioId").asText()).isEqualTo(socio.toString());
        }
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        return p;
    }
}
