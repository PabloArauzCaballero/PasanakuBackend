package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19 R19-05 · el lado productor del pacto {@code aportes-garantia-cuota-en-mora.json}: lo que {@code aportes} publica
 * cuando una cuota pasa a {@code EN_MORA} trae al menos los campos que {@code garantia} lee. Postgres real, rol
 * {@code svc_aportes}, datos sinteticos.
 */
class CU21PactoCuotaEnMoraTest extends BaseDeMoraAlAbrir {

    @Test
    @DisplayName(
            "cuadre: pacto con garantia (R19-05) · productor: la mora por vencimiento publica todos los campos del pacto "
                    + "cuota_en_mora, con el saldo en dos decimales y los dias de mora desde el fin de la gracia")
    void cumpleElPactoConGarantia() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/aportes-garantia-cuota-en-mora.json";
        while (raiz != null && !Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).as("el pacto " + archivo + " esta en el repositorio").isNotNull();
        JsonNode pacto = new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo), StandardCharsets.UTF_8));
        assertThat(pacto.path("productor").asText()).isEqualTo("aportes");
        assertThat(pacto.path("consumidor").asText()).isEqualTo("garantia");

        var p = fixtura.periodoAbierto(1, LIMITE_1, GRACIA_1);
        procesar(evento(periodo(p, p.periodoId(), 1, LIMITE_1, GRACIA_1)), el(LIMITE_1.minusDays(20)));
        UUID cuota = dsl.fetchOne("SELECT id FROM aportes.obligacion_aporte WHERE periodo_id = ?", p.periodoId())
                .get(0, UUID.class);
        assertThat(vencer(el(GRACIA_1.plusDays(2)))).isEqualTo(1);

        var fila = dsl.fetchOne(
                "SELECT payload::text, agregado FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                pacto.path("tipo").asText(),
                cuota);
        assertThat(fila.get(1, String.class)).isEqualTo(pacto.path("agregado").asText());
        JsonNode emitido = new ObjectMapper().readTree(fila.get(0, String.class));
        var campos = new ArrayList<String>();
        pacto.path("campos").fieldNames().forEachRemaining(campos::add);
        for (String campo : campos) {
            assertThat(emitido.has(campo)).as("el evento trae " + campo).isTrue();
        }
        for (JsonNode exigido : pacto.path("consumidorExige")) {
            assertThat(emitido.has(exigido.asText()))
                    .as("exige " + exigido.asText())
                    .isTrue();
        }
        assertThat(emitido.has("periodoAbiertoId"))
                .as("opcional: solo con la apertura")
                .isFalse();
        assertThat(emitido.path("montoPendiente").asText()).isEqualTo("500.00");
        assertThat(emitido.path("diasMora").asInt()).isEqualTo(2);
        assertThat(emitido.path("origenDeteccion").asText()).isEqualTo("AUTOMATICO_VENCIMIENTO");
        assertThat(emitido.path("disparador").asText()).isEqualTo("VENCIMIENTO_DE_GRACIA");
        // H2.S1.M9 · aditivo: el ultimo dia de gracia, con el que garantia aplica la cobertura y el recargo.
        assertThat(emitido.path("finDeGracia").asText()).isEqualTo(GRACIA_1.toString());
        assertThat(pacto.path("camposOpcionales").has("finDeGracia")).isTrue();
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.aportes.cuota_en_mora");
    }
}
