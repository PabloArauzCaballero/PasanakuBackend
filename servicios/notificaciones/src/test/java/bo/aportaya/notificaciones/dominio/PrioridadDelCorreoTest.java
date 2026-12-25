package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PrioridadDelCorreoTest {

    @ParameterizedTest(name = "{0} -> {3}")
    @CsvSource({
        "CUENTA_BLOQUEADA, SEGURIDAD, true, SEGURIDAD",
        "MORA_APLICADA, COBRANZA, true, OBLIGATORIO",
        "DESCARGO_HABILITADO, REGULATORIA, true, OBLIGATORIO",
        "RETIRO_FALLIDO, TRANSACCIONAL, true, OBLIGATORIO",
        "REVERSO_APLICADO, TRANSACCIONAL, true, OBLIGATORIO",
        "ENTREGA_ACREDITADA, TRANSACCIONAL, true, OBLIGATORIO",
        "RECARGA_ACREDITADA, TRANSACCIONAL, true, SOLO_EN_LA_APP",
        "APORTE_POR_VENCER, COBRANZA, false, SOLO_EN_LA_APP",
        "INSIGNIA_OTORGADA, COMERCIAL, false, SOLO_EN_LA_APP",
        "UNO_QUE_NADIE_CLASIFICO, TRANSACCIONAL, true, OBLIGATORIO"
    })
    @DisplayName("la seguridad primero, lo obligatorio despues, y lo que solo confirma queda en la app")
    void reparto(String tipo, String categoria, boolean obligatorio, PrioridadDelCorreo esperada) {
        assertThat(PrioridadDelCorreo.de(tipo, categoria, obligatorio)).isEqualTo(esperada);
    }

    @Test
    @DisplayName("ningun aviso del catalogo se queda sin salida: lo que no va por correo tiene la app")
    void siempreQuedaLaApp() throws Exception {
        var semilla = new ObjectMapper()
                .readTree(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../infra/seeders/minimos/15-eventos-y-plantillas.json")
                        .normalize()
                        .toFile());
        List<String> sinApp = new ArrayList<>();
        for (var bloque : semilla.path("bloques")) {
            if (!"evento_notificable".equals(bloque.path("tabla").asText())) {
                continue;
            }
            for (var e : bloque.path("filas")) {
                String tipo = e.path("tipo").asText();
                if (PrioridadDelCorreo.de(
                                        tipo,
                                        e.path("categoria").asText(),
                                        e.path("es_obligatorio").asBoolean())
                                == PrioridadDelCorreo.SOLO_EN_LA_APP
                        && !e.path("canales_permitidos").asText().contains("IN_APP")) {
                    sinApp.add(tipo);
                }
            }
        }
        assertThat(sinApp).isEmpty();
    }
}
