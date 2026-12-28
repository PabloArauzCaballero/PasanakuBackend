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

/** Condicion 195 · Soporte o Riesgos frenaron una votacion: se entera todo el grupo. El cuerpo sale del pacto. */
class AvisoDeVotacionFrenadaRepositorioTest extends BaseDeMovimientos {

    private static final String FRENADA = "grupos.votacion_frenada";

    private static ObjectNode delPacto(UUID... personas) throws IOException {
        JsonNode pacto = new ObjectMapper()
                .readTree(Files.readString(
                        Path.of("../../contratos/pactos/grupos-notificaciones-votacion-frenada.json")));
        ObjectNode cuerpo = pacto.path("ejemplo").deepCopy();
        var lista = cuerpo.putArray("usuarioIds");
        for (UUID p : personas) {
            lista.add(p.toString());
        }
        return cuerpo;
    }

    @Test
    @DisplayName("uno por integrante aunque el evento se repita, con el grupo y que se votaba, sin nombrar a nadie")
    void unoPorIntegrante() throws IOException {
        UUID una = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID acuerdo = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String cuerpo = delPacto(una, otra, una).toString();

        llega(FRENADA, evento, acuerdo, DE_NOCHE, cuerpo);
        llega(FRENADA, evento, acuerdo, DE_NOCHE, cuerpo);

        for (UUID persona : new UUID[] {una, otra}) {
            assertThat(bandeja(persona))
                    .singleElement()
                    .asString()
                    .startsWith("Se detuvo una votación de tu grupo |")
                    .contains("«Las vecinas»")
                    .contains("terminar el grupo antes de tiempo")
                    .doesNotContain("{{")
                    .doesNotContainIgnoringCase("motivo")
                    .doesNotContain(una.toString())
                    .doesNotContain(otra.toString());
        }
    }

    @Test
    @DisplayName("sin integrantes no avisa a nadie, y un tipo fuera del pacto se rechaza")
    void bordes() throws IOException {
        UUID acuerdo = UUID.randomUUID();
        assertThat(llega(
                        FRENADA,
                        UUID.randomUUID(),
                        acuerdo,
                        DE_NOCHE,
                        delPacto().toString()))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
        String ajeno = delPacto(fixtura.usuario()).put("tipo", "OTRA_COSA").toString();
        assertThatThrownBy(() -> llega(FRENADA, UUID.randomUUID(), acuerdo, DE_NOCHE, ajeno))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
