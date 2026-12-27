package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La persona enciende o apaga el pago automatico: la mitad CONSUMIDORA del pacto
 * {@code aportes-notificaciones-pago-automatico-cambiado.json}, con la base real. La productora es
 * {@code CU21PagoAutomaticoDeLaPersonaTest}, en aportes.
 */
class PagoAutomaticoCambiadoRepositorioTest extends BaseDeMovimientos {

    private static final UUID PARTICIPANTE = UUID.fromString("d1490000-0000-4000-8000-000000000001");

    @Test
    @DisplayName(
            "correcto y limite · un aviso por cambio, aunque sean el mismo dia; el mismo evento dos veces, uno solo")
    void unAvisoPorCambio() throws IOException {
        UUID persona = fixtura.usuario();
        ObjectNode cuerpo = ejemplo(persona);
        UUID evento = UUID.randomUUID();

        assertThat(cambio(evento, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(cambio(evento, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Encendiste el pago automático |")
                .contains("Si no fuiste vos");

        cambio(UUID.randomUUID(), cuerpo.put("activo", false));
        assertThat(bandeja(persona)).hasSize(2).anySatisfy(a -> assertThat(a.toString())
                .startsWith("Apagaste el pago automático |"));
        cambio(UUID.randomUUID(), cuerpo.put("activo", true));
        assertThat(bandeja(persona)).hasSize(3);
    }

    @Test
    @DisplayName("invalido · si no dice como quedo, va a la cola de fallos y no se avisa cualquier cosa")
    void sinSaberComoQuedo() throws IOException {
        UUID persona = fixtura.usuario();
        ObjectNode cuerpo = ejemplo(persona);

        assertThatThrownBy(() -> cambio(UUID.randomUUID(), cuerpo.put("activo", "si")))
                .isInstanceOf(IllegalArgumentException.class);
        cuerpo.remove("activo");
        assertThatThrownBy(() -> cambio(UUID.randomUUID(), cuerpo)).isInstanceOf(IllegalArgumentException.class);
        assertThat(bandeja(persona)).isEmpty();
    }

    private Resultado cambio(UUID evento, JsonNode cuerpo) {
        return llega("aportes.pago_automatico_cambiado", evento, PARTICIPANTE, DE_NOCHE, cuerpo.toString());
    }

    private static ObjectNode ejemplo(UUID persona) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        var pacto = new ObjectMapper()
                .readTree(raiz.resolve("contratos/pactos/aportes-notificaciones-pago-automatico-cambiado.json")
                        .toFile());
        assertThat(pacto.path("topico").asText()).isEqualTo("aportaya.aportes.pago_automatico_cambiado");
        return ((ObjectNode) pacto.path("ejemplo")).put("usuarioId", persona.toString());
    }
}
