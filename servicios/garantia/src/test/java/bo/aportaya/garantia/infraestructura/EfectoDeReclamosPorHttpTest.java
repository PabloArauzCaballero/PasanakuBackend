package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.dominio.puertos.EfectoDeReclamos.Decision;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * El adaptador REAL {@link EfectoDeReclamosPorHttp} contra el ejemplo del pacto
 * {@code contratos/pactos/garantia-cumplimiento-reclamo-que-frena.json}, en los tres niveles: correcto, limite e invalido.
 * Lado CONSUMIDOR; el productor lo cubre {@code FrenoDeReclamoPactoWebTest} de cumplimiento.
 */
class EfectoDeReclamosPorHttpTest {

    private static final String PACTO = "contratos/pactos/garantia-cumplimiento-reclamo-que-frena.json";
    private static final CredencialDeServicio CUENTA = CredencialDeServicio.fija("cuenta-de-garantia");

    private static JsonNode ejemplo(String id) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("existe el pacto").isNotNull();
        for (JsonNode i : new ObjectMapper().readTree(p.resolve(PACTO).toFile()).path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo");
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    private static UUID persona(JsonNode ejemplo) {
        return UUID.fromString(ejemplo.path("usuarioId").asText());
    }

    private static EfectoDeReclamosPorHttp contra(
            DependidoDeEnsayo cumplimiento, Duration espera, CredencialDeServicio cuenta) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout((int) espera.toMillis());
        return new EfectoDeReclamosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                cumplimiento.urlBase(),
                ConfiguracionDeCircuito.porOmision(),
                cuenta);
    }

    private static EfectoDeReclamosPorHttp contra(DependidoDeEnsayo cumplimiento) {
        return contra(cumplimiento, Duration.ofSeconds(1), CUENTA);
    }

    @Test
    @DisplayName("CORRECTO · «no frena» procede y «frena» frena, preguntando con la cuenta de garantia")
    void elPacto() throws IOException {
        JsonNode libre = ejemplo("sin-reclamo-que-frene");
        JsonNode frena = ejemplo("con-reclamo-que-frena");
        List<String> credenciales = new ArrayList<>();
        CredencialDeServicio cuenta = () -> {
            credenciales.add("pedida");
            return CUENTA.vigente();
        };
        try (var cumplimiento = new DependidoDeEnsayo().responder(200, libre.toString())) {
            assertThat(contra(cumplimiento, Duration.ofSeconds(1), cuenta).sobreLaDeudaDe(persona(libre)))
                    .isEqualTo(Decision.PROCEDE);
            cumplimiento.responder(200, frena.toString());
            assertThat(contra(cumplimiento).sobreLaDeudaDe(persona(frena))).isEqualTo(Decision.FRENA);
        }
        assertThat(credenciales).hasSize(1);
    }

    @Test
    @DisplayName("LIMITE · un «no frena» que es de OTRA persona, o que no dice de quien es, no dice nada")
    void deOtraPersona() throws IOException {
        JsonNode libre = ejemplo("sin-reclamo-que-frene");
        try (var cumplimiento = new DependidoDeEnsayo().responder(200, libre.toString())) {
            assertThat(contra(cumplimiento).sobreLaDeudaDe(UUID.randomUUID())).isEqualTo(Decision.NO_SE_SUPO);
            cumplimiento.responder(200, "{\"frena\":false}");
            assertThat(contra(cumplimiento).sobreLaDeudaDe(persona(libre))).isEqualTo(Decision.NO_SE_SUPO);
        }
    }

    @Test
    @DisplayName("INVALIDO · sin credencial no se sabe y no se llama a nadie")
    void sinCredencial() throws IOException {
        JsonNode libre = ejemplo("sin-reclamo-que-frene");
        try (var cumplimiento = new DependidoDeEnsayo().responder(200, libre.toString())) {
            var efecto = contra(cumplimiento, Duration.ofSeconds(1), java.util.Optional::empty);
            assertThat(efecto.sobreLaDeudaDe(persona(libre))).isEqualTo(Decision.NO_SE_SUPO);
            assertThat(cumplimiento.peticionesRecibidas()).isZero();
        }
    }

    @Test
    @DisplayName(
            "INVALIDO · 401, 403, 404, 500 y 503, o un cuerpo que no es el del pacto, son «no se supo»: ni hay ni no hay reclamo")
    void loQueNoSeEntiende() throws IOException {
        UUID persona = persona(ejemplo("sin-reclamo-que-frene"));
        for (int estado : new int[] {401, 403, 404, 500, 503}) {
            try (var cumplimiento = new DependidoDeEnsayo().responder(estado, "{}")) {
                assertThat(contra(cumplimiento).sobreLaDeudaDe(persona))
                        .as("%s", estado)
                        .isEqualTo(Decision.NO_SE_SUPO);
            }
        }
        String mio = "{\"usuarioId\":\"" + persona + "\"";
        for (String cuerpo : List.of(
                "",
                "no es json",
                "null",
                "{}",
                "[]",
                mio + "}",
                mio + ",\"frena\":null}",
                mio + ",\"frena\":\"false\"}")) {
            try (var cumplimiento = new DependidoDeEnsayo().responder(200, cuerpo)) {
                assertThat(contra(cumplimiento).sobreLaDeudaDe(persona))
                        .as("«%s»", cuerpo)
                        .isEqualTo(Decision.NO_SE_SUPO);
            }
        }
    }

    @Test
    @DisplayName("INVALIDO · cumplimiento mas lento que el tiempo maximo y cumplimiento caido son «no se supo»")
    void lentoOCaido() throws IOException {
        JsonNode libre = ejemplo("sin-reclamo-que-frene");
        try (var cumplimiento =
                new DependidoDeEnsayo().responder(200, libre.toString()).tardar(1500)) {
            assertThat(contra(cumplimiento, Duration.ofMillis(300), CUENTA).sobreLaDeudaDe(persona(libre)))
                    .isEqualTo(Decision.NO_SE_SUPO);
            cumplimiento.caer();
            assertThat(contra(cumplimiento).sobreLaDeudaDe(persona(libre))).isEqualTo(Decision.NO_SE_SUPO);
        }
    }

    @Test
    @DisplayName("INVALIDO · con la ventana llena de caidas el circuito se abre y deja de llamar, y sigue sin saberse")
    void circuitoAbiertoNoLlama() throws IOException {
        UUID persona = persona(ejemplo("sin-reclamo-que-frene"));
        try (var cumplimiento = new DependidoDeEnsayo().responder(503, "{}")) {
            var efecto = contra(cumplimiento);
            for (int i = 0; i < 10; i++) {
                assertThat(efecto.sobreLaDeudaDe(persona)).isEqualTo(Decision.NO_SE_SUPO);
            }
            int llamadas = cumplimiento.peticionesRecibidas();
            assertThat(efecto.sobreLaDeudaDe(persona)).isEqualTo(Decision.NO_SE_SUPO);
            assertThat(efecto.estadoDelCircuito())
                    .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN);
            assertThat(cumplimiento.peticionesRecibidas()).isEqualTo(llamadas);
        }
    }
}
