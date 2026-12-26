package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos.Admisibilidad;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * REV1-R3-05 · el adaptador REAL {@link HechosDeGruposPorHttp} (no el doble de los casos de uso) contra un servidor HTTP
 * local, en tres niveles. Lo que importa: todo lo que no sea un 200 legible y completo es {@code Optional.empty()}, y
 * {@code PertenenciaDelParticipante.esDelUsuario} convierte ese vacio en AP-CU21-07 (lo prueba
 * {@code CU21ObligacionesDelParticipanteTest.gruposCaido}). Antes un 5xx salia como {@code ErrorDeDominio} → AP-DOM-01
 * con el nombre del dependido en el mensaje, y un cuerpo ilegible como 500.
 *
 * <p>El servidor es un doble declarado ({@link DependidoDeEnsayo}); el productor real de
 * {@code GET /grupos/obligaciones/admisibilidad} lo cubre su propia prueba en `grupos`.
 */
class HechosDeGruposPorHttpTest {

    private static final UUID PARTICIPANTE = UUID.fromString("c3050000-0000-4000-8000-000000000001");
    private static final UUID PERIODO = UUID.fromString("c3050000-0000-4000-8000-000000000002");

    private static HechosDeGruposPorHttp contra(DependidoDeEnsayo grupos) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new HechosDeGruposPorHttp(
                RestClient.builder().requestFactory(fabrica),
                grupos.urlBase(),
                new ConfiguracionDeCircuito(10, 50, java.time.Duration.ofSeconds(30), 3));
    }

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName("CORRECTO · un 200 del contrato se lee tal cual: es del usuario y el periodo esta abierto")
    void correcto() {
        try (var grupos = new DependidoDeEnsayo().responder(200, "{\"esDelUsuario\":true,\"periodoAbierto\":true}")) {
            assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO)).contains(new Admisibilidad(true, true));
            assertThat(grupos.peticionesRecibidas()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("CORRECTO · B-58: con grupos 1.1.0 el 200 trae el rotulo del periodo y se lee tal cual")
    void correctoConRotulo() {
        try (var grupos = new DependidoDeEnsayo()
                .responder(
                        200,
                        "{\"esDelUsuario\":true,\"periodoAbierto\":true,\"grupoNombre\":\"Pasanaku B58\",\"periodoNumero\":2}")) {
            assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO))
                    .contains(new Admisibilidad(
                            true,
                            true,
                            java.util.Optional.of(new HechosDeGrupos.Rotulo("Pasanaku B58", 2)),
                            java.util.Optional.empty()));
        }
    }

    @Test
    @DisplayName("LIMITE · B-58: un rotulo a medias (sin numero, numero 0 o nombre vacio) no se completa: sin rotulo")
    void rotuloAMediasSeOmite() {
        for (String cuerpo : java.util.List.of(
                "{\"esDelUsuario\":true,\"periodoAbierto\":true,\"grupoNombre\":\"Pasanaku B58\"}",
                "{\"esDelUsuario\":true,\"periodoAbierto\":true,\"grupoNombre\":\"Pasanaku B58\",\"periodoNumero\":0}",
                "{\"esDelUsuario\":true,\"periodoAbierto\":true,\"grupoNombre\":\" \",\"periodoNumero\":2}")) {
            try (var grupos = new DependidoDeEnsayo().responder(200, cuerpo)) {
                assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO)).contains(new Admisibilidad(true, true));
            }
        }
    }

    @Test
    @DisplayName("CORRECTO · participaDesde se lee; LIMITE · una fecha que no se entiende es no tenerla")
    void participaDesde() {
        for (var caso : java.util.Map.of(
                        "2026-11-02T08:30:00.5Z",
                        java.util.Optional.of(java.time.Instant.parse("2026-11-02T08:30:00.5Z")),
                        "2026-11-02",
                        java.util.Optional.<java.time.Instant>empty(),
                        "",
                        java.util.Optional.<java.time.Instant>empty())
                .entrySet()) {
            try (var grupos = new DependidoDeEnsayo()
                    .responder(
                            200,
                            "{\"esDelUsuario\":true,\"periodoAbierto\":true,\"participaDesde\":\"" + caso.getKey()
                                    + "\"}")) {
                assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO))
                        .as(caso.getKey())
                        .contains(new Admisibilidad(true, true, java.util.Optional.empty(), caso.getValue()));
            }
        }
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName("LIMITE · un 200 que dice que NO es del usuario es una respuesta (404 aguas arriba), no una falla")
    void noEsDelUsuario() {
        try (var grupos = new DependidoDeEnsayo().responder(200, "{\"esDelUsuario\":false,\"periodoAbierto\":false}")) {
            var adaptador = contra(grupos);
            assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO)).contains(new Admisibilidad(false, false));
            assertThat(adaptador.estadoDelCircuito()).isEqualTo(CircuitBreaker.State.CLOSED);
        }
    }

    @Test
    @DisplayName("LIMITE · campos que el contrato agregue despues no rompen al consumidor")
    void ignoraCamposDeMas() {
        try (var grupos = new DependidoDeEnsayo()
                .responder(200, "{\"campoNuevo\":1,\"esDelUsuario\":true,\"periodoAbierto\":false}")) {
            assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO)).contains(new Admisibilidad(true, false));
        }
    }

    // ---------------------------------------------------------------- invalido

    @Test
    @DisplayName("rechaza un 5xx de grupos como vacio (→ AP-CU21-07), no como AP-DOM-01: no lanza ErrorDeDominio"
            + " (REV1-R3-05)")
    void rechazaUn5xxComoNoVerificable() {
        for (int estado : new int[] {500, 502, 503, 504}) {
            try (var grupos = new DependidoDeEnsayo().responder(estado, "{\"codigo\":\"AP-DOM-01\"}")) {
                var adaptador = contra(grupos);
                assertThatCode(() -> assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO))
                                .as("estado %s", estado)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    @DisplayName("rechaza un 4xx de grupos como vacio y sin abrir el circuito (es una respuesta del negocio)")
    void rechazaUn4xx() {
        for (int estado : new int[] {400, 401, 403, 404, 422}) {
            try (var grupos = new DependidoDeEnsayo().responder(estado, "{}")) {
                var adaptador = contra(grupos);
                assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO))
                        .as("estado %s", estado)
                        .isEmpty();
                assertThat(adaptador.estadoDelCircuito()).isEqualTo(CircuitBreaker.State.CLOSED);
            }
        }
    }

    @Test
    @DisplayName("rechaza un cuerpo roto, vacio o incompleto como vacio: no sale como 500 ni se completa con false"
            + " (REV1-R3-05)")
    void rechazaUnCuerpoQueNoCumpleElContrato() {
        String[] malos = {
            "esto no es json",
            "",
            "null",
            "[]",
            "{}",
            "{\"esDelUsuario\":true}",
            "{\"periodoAbierto\":true}",
            "{\"esDelUsuario\":\"quiza\",\"periodoAbierto\":true}",
        };
        for (String cuerpo : malos) {
            try (var grupos = new DependidoDeEnsayo().responder(200, cuerpo)) {
                var adaptador = contra(grupos);
                assertThatCode(() -> assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO))
                                .as("cuerpo %s", cuerpo)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    @DisplayName("rechaza esperar a un grupos lento: el tiempo maximo corta y el resultado es vacio")
    void rechazaUnGruposLento() {
        try (var grupos = new DependidoDeEnsayo()
                .tardar(1500)
                .responder(200, "{\"esDelUsuario\":true,\"periodoAbierto\":true}")) {
            long antes = System.nanoTime();

            assertThat(contra(grupos).admisibilidad(PARTICIPANTE, PERIODO)).isEmpty();

            assertThat((System.nanoTime() - antes) / 1_000_000).isLessThan(1200);
        }
    }

    @Test
    @DisplayName("rechaza con grupos apagado: nadie escucha y el resultado es vacio")
    void rechazaConGruposApagado() {
        try (var grupos = new DependidoDeEnsayo().responder(200, "{\"esDelUsuario\":true,\"periodoAbierto\":true}")) {
            var adaptador = contra(grupos);
            grupos.caer();

            assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO)).isEmpty();
        }
    }

    @Test
    @DisplayName("rechaza seguir llamando tras una ventana de 5xx: el circuito se abre y responde vacio sin llamar")
    void rechazaLlamarConElCircuitoAbierto() {
        try (var grupos = new DependidoDeEnsayo().responder(503, "{}")) {
            var adaptador = contra(grupos);
            for (int i = 0; i < 10; i++) {
                assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO)).isEmpty();
            }
            assertThat(adaptador.estadoDelCircuito()).isEqualTo(CircuitBreaker.State.OPEN);
            int antes = grupos.peticionesRecibidas();

            assertThat(adaptador.admisibilidad(PARTICIPANTE, PERIODO)).isEmpty();
            assertThat(grupos.peticionesRecibidas()).isEqualTo(antes);
        }
    }
}
