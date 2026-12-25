package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.consumo.ConsumidorDeCuentasDeNegocioKafka;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-149 · cambio la cuenta de un negocio: a quien se le avisa. Los dos eventos salen de sus pactos; el rol es el real. */
class CU149AvisoDeCuentaCambiadaTest extends BaseDeSocios {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DE_NUCLEO = "nucleo-financiero-publicidad-cuenta-de-negocio-registrada.json";
    private static final String A_NOTIFICACIONES = "publicidad-notificaciones-cuenta-de-negocio-cambiada.json";
    private static final Instant CUANDO = Instant.parse("2026-12-25T12:00:00Z");

    private SimpleMeterRegistry metricas;
    private ConsumidorDeCuentasDeNegocioKafka consumidor;
    private UUID socio;

    @BeforeEach
    void armar() {
        metricas = new SimpleMeterRegistry();
        consumidor = new ConsumidorDeCuentasDeNegocioKafka(
                datos, transacciones, new VinculosDelSocioRepositorio(), new Outbox("publicidad"), metricas);
        socio = socioActivoConProducto();
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE socio_comercial_id = ?",
                socio);
    }

    private static JsonNode pacto(String nombre) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        return JSON.readTree(Files.readString(p.resolve("contratos/pactos").resolve(nombre)));
    }

    private static String cuentaDe(UUID negocio, String motivo) throws IOException {
        return ((ObjectNode) pacto(DE_NUCLEO).path("ejemplo"))
                .put("socioComercialId", negocio.toString())
                .put("motivo", motivo)
                .toString();
    }

    private int llega(String evento) {
        return consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), CUANDO, evento);
    }

    private List<JsonNode> publicados() throws IOException {
        List<JsonNode> todos = new ArrayList<>();
        for (var f : fixtura.fetch(
                """
                SELECT payload::text FROM publicidad.evento_dominio
                 WHERE tipo = 'publicidad.cuenta_de_negocio_cambiada' AND agregado_id = ?
                """,
                socio)) {
            todos.add(JSON.readTree(f.get(0, String.class)));
        }
        return todos;
    }

    private static List<String> destinatarios(JsonNode evento) {
        List<String> ids = new ArrayList<>();
        evento.path("destinatariosDelNegocio").forEach(n -> ids.add(n.asText()));
        return ids;
    }

    @Test
    @DisplayName("limite: al cambiar la cuenta se avisa a quienes manejan la caja de todo el negocio, y a nadie más")
    void aQuienesManejanLaCaja() throws Exception {
        UUID admin = vinculado(socio, "ADMIN");
        UUID ventas = vinculado(socio, "VENTAS");
        vinculado(socio, "ATENCION");
        UUID deUnaSucursal = vinculado(socio, "VENTAS");
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET alcance_sucursales = 'ELEGIDAS' WHERE usuario_id = ?",
                deUnaSucursal);

        assertThat(llega(cuentaDe(socio, "CAMBIO"))).isEqualTo(2);

        assertThat(publicados()).singleElement().satisfies(e -> {
            assertThat(destinatarios(e)).containsExactlyInAnyOrder(admin.toString(), ventas.toString());
            assertThat(e.path("motivo").asText()).isEqualTo("CAMBIO");
            assertThat(Instant.parse(e.path("ocurridoEn").asText())).isEqualTo(CUANDO);
            List<String> campos = new ArrayList<>();
            e.fieldNames().forEachRemaining(campos::add);
            List<String> delPacto = new ArrayList<>();
            pacto(A_NOTIFICACIONES).path("campos").fieldNames().forEachRemaining(delPacto::add);
            assertThat(campos).as("lo que dice el pacto y nada mas").containsExactlyInAnyOrderElementsOf(delPacto);
        });
    }

    @Test
    @DisplayName("evento duplicado de la cuenta: avisa una vez; registrar otra vez la cuenta avisa de nuevo")
    void repetido() throws Exception {
        vinculado(socio, "ADMIN");
        String evento = cuentaDe(socio, "ALTA");
        UUID id = UUID.randomUUID();
        assertThat(consumidor.procesar(id, UUID.randomUUID(), CUANDO, evento)).isEqualTo(1);
        assertThat(consumidor.procesar(id, UUID.randomUUID(), CUANDO, evento)).isZero();
        assertThat(publicados()).hasSize(1);
        assertThat(llega(evento)).isEqualTo(1);
        assertThat(publicados()).hasSize(2);
        assertThat(sinDestinatario()).isZero();
    }

    @Test
    @DisplayName("limite de 20 personas por evento: con 21 salen dos y nadie queda sin aviso")
    void masDeVeinte() throws Exception {
        List<String> todas = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            todas.add(vinculado(socio, "ADMIN").toString());
        }
        assertThat(llega(cuentaDe(socio, "CAMBIO"))).isEqualTo(21);
        var eventos = publicados();
        assertThat(eventos).hasSize(2).allMatch(e -> destinatarios(e).size() <= 20);
        assertThat(eventos.stream().flatMap(e -> destinatarios(e).stream())).containsExactlyInAnyOrderElementsOf(todas);
    }

    @Test
    @DisplayName("limite: sin nadie que maneje la caja no se publica, y queda contado para Operaciones")
    void sinNadie() throws Exception {
        vinculado(socio, "ATENCION");
        assertThat(llega(cuentaDe(socio, "ALTA"))).isZero();
        assertThat(publicados()).isEmpty();
        assertThat(sinDestinatario()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un negocio desconocido, un motivo que no existe o un cuerpo roto: van a la cola muerta")
    void invalidos() throws Exception {
        String deOtro = cuentaDe(UUID.randomUUID(), "CAMBIO");
        assertThatThrownBy(() -> llega(deOtro)).isInstanceOf(IllegalStateException.class);
        String raro = cuentaDe(socio, "OTRO");
        assertThatThrownBy(() -> llega(raro)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> llega("{roto")).isInstanceOf(IllegalArgumentException.class);
        assertThat(publicados()).isEmpty();
    }

    private double sinDestinatario() {
        return metricas.counter("aportaya.publicidad.cuenta_de_negocio.sin_destinatario")
                .count();
    }
}
