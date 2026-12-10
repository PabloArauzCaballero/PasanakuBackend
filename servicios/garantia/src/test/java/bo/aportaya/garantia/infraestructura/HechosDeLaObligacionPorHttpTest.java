package bo.aportaya.garantia.infraestructura;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.dominio.puertos.HechosDeLaObligacion.Lectura.Veredicto;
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
 * H1.S2.M2 · la mitad CONSUMIDORA del pacto {@code garantia-aportes-hechos-de-la-obligacion}: el adaptador REAL contra un
 * servidor local (los ejemplos del pacto como cuerpo) y un dueno caido, en tres niveles (regla 65). La mitad productora la
 * prueba {@code HechosDeLaObligacionPactoWebTest} de aportes.
 */
class HechosDeLaObligacionPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID VENCIDA = UUID.fromString("f2500000-0000-4000-8000-000000000001");
    private static final UUID SALDADA = UUID.fromString("f2500000-0000-4000-8000-000000000011");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-garantia");

    private DependidoDeEnsayo aportes;

    @AfterEach
    void apagar() {
        if (aportes != null) {
            aportes.close();
        }
    }

    private static String ejemplo(String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/garantia-aportes-hechos-de-la-obligacion.json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        var arbol = JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
        for (var i : arbol.path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return JSON.writeValueAsString(i.at("/respuesta/ejemplo"));
            }
        }
        throw new IllegalStateException("el pacto no tiene " + interaccion);
    }

    private HechosDeLaObligacionPorHttp contra(int estado, String cuerpo) {
        return contra(estado, cuerpo, SERVICIO, 10);
    }

    private HechosDeLaObligacionPorHttp contra(
            int estado, String cuerpo, CredencialDeServicio credencial, int ventana) {
        aportes = new DependidoDeEnsayo().responder(estado, cuerpo);
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new HechosDeLaObligacionPorHttp(
                RestClient.builder().requestFactory(fabrica),
                aportes.urlBase(),
                new ConfiguracionDeCircuito(ventana, 50, Duration.ofMillis(400), 3),
                credencial);
    }

    private static String cuerpoDe(UUID obligacion, String saldo, int dias) {
        return "{\"obligacionId\":\"" + obligacion + "\",\"grupoId\":\"" + UUID.randomUUID() + "\",\"periodoId\":\""
                + UUID.randomUUID() + "\",\"cupoId\":\"" + UUID.randomUUID() + "\",\"participanteId\":\""
                + UUID.randomUUID()
                + "\",\"tipo\":\"APORTE_PERIODICO\",\"estado\":\"EN_MORA\",\"saldoPendiente\":{\"monto\":\""
                + saldo + "\",\"moneda\":\"BOB\"},\"diasMora\":" + dias + "}";
    }

    @Test
    @DisplayName("CORRECTO · el ejemplo del pacto: saldo exacto y dias de mora como los publica aportes")
    void correcto() throws Exception {
        var lectura = contra(200, ejemplo("vencida")).de(VENCIDA);

        assertThat(lectura.veredicto()).isEqualTo(Veredicto.HAY);
        assertThat(lectura.hechos().saldoPendiente()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(lectura.hechos().diasMora()).isEqualTo(7);
        assertThat(lectura.hechos().obligacionId()).isEqualTo(VENCIDA);
        assertThat(aportes.peticionesRecibidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("LIMITE · saldada: saldo 0.00 y 0 dias es una respuesta VALIDA (cero no es caido); 404 es NO_EXISTE")
    void limite() throws Exception {
        var saldada = contra(200, ejemplo("saldada")).de(SALDADA);
        assertThat(saldada.veredicto()).isEqualTo(Veredicto.HAY);
        assertThat(saldada.hechos().saldoPendiente().esCero()).isTrue();
        assertThat(saldada.hechos().diasMora()).isZero();
        apagar();

        var adaptador = contra(404, "");
        assertThat(adaptador.de(VENCIDA).veredicto()).isEqualTo(Veredicto.NO_EXISTE);
        assertThat(adaptador.estadoDelCircuito())
                .as("un 404 es del negocio: no abre el circuito")
                .isEqualTo(CLOSED);
    }

    @Test
    @DisplayName(
            "INVALIDO · 500, 403, JSON roto, respuesta de OTRA obligacion, saldo negativo, escala rara o dias negativos: NO_SE_SABE")
    void respuestasMalas() throws Exception {
        for (int estado : new int[] {500, 403, 401}) {
            assertThat(contra(estado, "{}").de(VENCIDA).veredicto()).isEqualTo(Veredicto.NO_SE_SABE);
            apagar();
        }
        for (String cuerpo : new String[] {
            "no es json",
            "{}",
            cuerpoDe(UUID.randomUUID(), "500.00", 7), // de otra obligacion
            cuerpoDe(VENCIDA, "-500.00", 7),
            cuerpoDe(VENCIDA, "500.0", 7),
            cuerpoDe(VENCIDA, "500.00", -1),
            cuerpoDe(VENCIDA, "500.00", 7).replace("\"moneda\":\"BOB\"", "\"moneda\":\"XXX\""),
            cuerpoDe(VENCIDA, "500.00", 7).replace("\"periodoId\"", "\"periodo\"")
        }) {
            assertThat(contra(200, cuerpo).de(VENCIDA).veredicto()).as(cuerpo).isEqualTo(Veredicto.NO_SE_SABE);
            apagar();
        }
    }

    @Test
    @DisplayName("INVALIDO · sin credencial de servicio no sale la peticion; un dueno lento o caido abre el circuito")
    void sinCredencialYCircuito() {
        var sinCredencial = contra(200, cuerpoDe(VENCIDA, "1.00", 1), CredencialDeServicio.ninguna(), 10);
        assertThat(sinCredencial.de(VENCIDA).veredicto()).isEqualTo(Veredicto.NO_SE_SABE);
        assertThat(aportes.peticionesRecibidas()).isZero();
        apagar();

        var adaptador = contra(200, cuerpoDe(VENCIDA, "1.00", 1), SERVICIO, 4);
        aportes.caer();
        for (int i = 0; i < 4; i++) {
            assertThat(adaptador.de(VENCIDA).veredicto()).isEqualTo(Veredicto.NO_SE_SABE);
        }
        assertThat(adaptador.estadoDelCircuito()).isEqualTo(OPEN);
        aportes.levantar();
        assertThat(adaptador.de(VENCIDA).veredicto())
                .as("abierto: no llama aunque aportes ya volvio")
                .isEqualTo(Veredicto.NO_SE_SABE);
    }
}
