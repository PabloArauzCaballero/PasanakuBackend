package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H12.S2.M1 · el borde de Kafka de los hechos consultados (D-16) lee el evento TAL COMO LO EMITE HOY el productor, sin
 * pedirle campos nuevos: {@code grupos.grupo_iniciado} con el ejemplo del pacto real
 * ({@code contratos/pactos/grupos-aportes-grupo-iniciado.json}); {@code grupos.sorteo_revelado} con la carga de
 * {@code CU60Sortear} ({@code grupoId}, {@code semilla}); {@code entregas.desembolso_acreditado} con la de
 * {@code CU28EmitirDesembolso} ({@code entregaId}, {@code referenciaProveedor}, {@code monto}, {@code moneda},
 * {@code asiento}). Lo mal formado es {@link IllegalArgumentException}: cola muerta sin reintento (B-13).
 */
class ConsumidorDeHechosConsultadosKafkaTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID EVENTO = UUID.randomUUID();

    private static ObjectNode grupoIniciado() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = JSON.readTree(
                Files.readString(raiz.resolve("contratos/pactos").resolve("grupos-aportes-grupo-iniciado.json")));
        return (ObjectNode) pacto.get("ejemplo").deepCopy();
    }

    private static ConsumerRecord<String, String> registro(String cuerpo, boolean conCabeceras) {
        var r = new ConsumerRecord<String, String>("topico", 0, 0L, "clave", cuerpo);
        if (conCabeceras) {
            r.headers().add("event_id", EVENTO.toString().getBytes(StandardCharsets.UTF_8));
            r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    private static final String DESEMBOLSO =
            """
            {"entregaId":"e0000000-0000-4000-8000-000000000051","referenciaProveedor":"REF-SINTETICA",
             "monto":"950.00","moneda":"BOB","asiento":{"lineas":[]}}""";

    @Test
    @DisplayName(
            "correcto: el ejemplo del pacto real de grupo_iniciado da grupo, cuposTotales y los participantes; sorteo y desembolso tal como los emiten CU-60 y CU-28")
    void correcto() throws IOException {
        var grupo = ConsumidorDeHechosConsultadosKafka.leerGrupoIniciado(
                registro(grupoIniciado().toString(), true));
        assertThat(grupo.eventoId()).isEqualTo(EVENTO);
        assertThat(grupo.grupoId()).isEqualTo(UUID.fromString("d0000000-0000-4000-8000-000000000001"));
        assertThat(grupo.cuposTotales()).isEqualTo(2);
        assertThat(grupo.participantes())
                .containsExactly(
                        UUID.fromString("d0000000-0000-4000-8000-000000000021"),
                        UUID.fromString("d0000000-0000-4000-8000-000000000022"));

        var sorteo = ConsumidorDeHechosConsultadosKafka.leerSorteo(
                registro("{\"grupoId\":\"d0000000-0000-4000-8000-000000000001\",\"semilla\":\"abc\"}", true));
        assertThat(sorteo.grupoId()).isEqualTo(UUID.fromString("d0000000-0000-4000-8000-000000000001"));

        var desembolso = ConsumidorDeHechosConsultadosKafka.leerDesembolso(registro(DESEMBOLSO, true));
        assertThat(desembolso.monto()).isEqualByComparingTo(new BigDecimal("950.00"));
        assertThat(desembolso.moneda()).isEqualTo("BOB");
    }

    @Test
    @DisplayName("limite: un campo de mas en el evento se ignora; desembolso de 0.00 se lee")
    void limite() throws IOException {
        var conDeMas = grupoIniciado().put("campoFuturo", "x");
        assertThat(ConsumidorDeHechosConsultadosKafka.leerGrupoIniciado(registro(conDeMas.toString(), true))
                        .participantes())
                .hasSize(2);
        assertThat(ConsumidorDeHechosConsultadosKafka.leerDesembolso(
                                registro(DESEMBOLSO.replace("950.00", "0.00"), true))
                        .monto())
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza mal formados: sin cabeceras, cuerpo que no es objeto, cupos vacios o distintos de cuposTotales, participante no uuid, monto negativo o con 3 decimales, moneda que no se opera")
    void invalido() throws IOException {
        var vacios = grupoIniciado();
        vacios.putArray("cupos");
        var distintos = grupoIniciado().put("cuposTotales", 3);
        var noUuid = grupoIniciado();
        ((ObjectNode) noUuid.withArray("cupos").get(0)).put("participanteId", "no-es-uuid");
        for (String malo : new String[] {vacios.toString(), distintos.toString(), noUuid.toString(), "[]", "no json"}) {
            assertThatThrownBy(() -> ConsumidorDeHechosConsultadosKafka.leerGrupoIniciado(registro(malo, true)))
                    .as(malo)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> ConsumidorDeHechosConsultadosKafka.leerGrupoIniciado(
                        registro(grupoIniciado().toString(), false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeHechosConsultadosKafka.leerSorteo(registro("{\"semilla\":\"x\"}", true)))
                .isInstanceOf(IllegalArgumentException.class);
        for (String monto : new String[] {"-1.00", "1.005", "uno"}) {
            assertThatThrownBy(() -> ConsumidorDeHechosConsultadosKafka.leerDesembolso(
                            registro(DESEMBOLSO.replace("950.00", monto), true)))
                    .as(monto)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> ConsumidorDeHechosConsultadosKafka.leerDesembolso(
                        registro(DESEMBOLSO.replace("BOB", "EUR"), true)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
