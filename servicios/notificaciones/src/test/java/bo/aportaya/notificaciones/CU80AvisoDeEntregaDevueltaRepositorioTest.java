package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El banco devolvio un cobro ya confirmado: la persona se entera de que corregir. Lee el ejemplo del pacto. */
class CU80AvisoDeEntregaDevueltaRepositorioTest extends BaseDeMovimientos {

    private static final String DEVUELTA = "entregas.desembolso_devuelto";
    private static final String ACREDITADO = "entregas.desembolso_acreditado";
    private static final Path PACTO =
            Path.of("../../contratos/pactos/entregas-notificaciones-desembolso-devuelto.json");

    private static ObjectNode delPacto(UUID persona) {
        try {
            var pacto = new ObjectMapper().readTree(Files.readString(PACTO));
            return ((ObjectNode) pacto.get("ejemplo")).put("usuarioId", persona == null ? "" : persona.toString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "CUENTA_INEXISTENTE, El número de cuenta no existe",
        "CUENTA_CERRADA, La cuenta está cerrada",
        "TITULAR_NO_COINCIDE, El nombre del titular no coincide",
        "MONEDA_INCOMPATIBLE, La cuenta es de otra moneda",
        "CUENTA_INACTIVA, La cuenta no puede recibir depósitos",
        "OTRO, Revisá los datos de tu cuenta de cobro",
        "UN_CODIGO_NUEVO, Revisá los datos de tu cuenta de cobro"
    })
    @DisplayName(
            "Dado un cobro que el banco devolvió porque la cuenta está cerrada · Cuando notificaciones lo consume · Entonces"
                    + " el beneficiario recibe una sola vez qué corregir y que su plata sigue reservada")
    void queCorregir(String motivo, String dice) {
        UUID persona = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        String cuerpo = delPacto(persona).put("motivo", motivo).toString();

        llega(DEVUELTA, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);
        llega(DEVUELTA, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Tu cobro volvió del banco |")
                .contains("1500.00", dice, "sigue reservada para tu turno")
                .doesNotContain(motivo);
    }

    @Test
    @DisplayName(
            "Dado un cobro devuelto y vuelto a pagar · Cuando se acredita el segundo pago · Entonces el beneficiario también recibe ese aviso")
    void vueltoAPagar() {
        UUID persona = fixtura.usuario();
        UUID primera = UUID.randomUUID();
        UUID segunda = UUID.randomUUID();

        llega(ACREDITADO, UUID.randomUUID(), primera, DE_NOCHE, acreditado(persona));
        llega(DEVUELTA, UUID.randomUUID(), primera, DE_NOCHE, delPacto(persona).toString());
        llega(ACREDITADO, UUID.randomUUID(), segunda, DE_NOCHE, acreditado(persona));
        llega(ACREDITADO, UUID.randomUUID(), segunda, DE_NOCHE, acreditado(persona));

        assertThat(bandeja(persona)).hasSize(3);
        assertThat(bandeja(persona).stream().filter(a -> a.toString().startsWith("¡Te tocó la bolsa! |")))
                .as("uno por cada pago")
                .hasSize(2);
    }

    private static String acreditado(UUID persona) {
        return "{\"entregaId\":\"%s\",\"grupoId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"1500.00\",\"moneda\":\"BOB\",\"referenciaProveedor\":\"r\"}"
                .formatted(UUID.randomUUID(), UUID.randomUUID(), persona);
    }

    @Test
    @DisplayName("evento duplicado: la devolucion del segundo pago es otra orden y tambien se avisa")
    void otraOrden() {
        UUID persona = fixtura.usuario();
        String cuerpo = delPacto(persona).toString();

        llega(DEVUELTA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);
        llega(DEVUELTA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);

        assertThat(bandeja(persona)).hasSize(2);
    }

    @Test
    @DisplayName("rechaza: sin persona no se avisa a nadie; sin motivo o sin importe el evento no se acepta")
    void incompletos() {
        assertThat(llega(
                        DEVUELTA,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        DE_NOCHE,
                        delPacto(null).toString()))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
        UUID persona = fixtura.usuario();
        for (String campo : new String[] {"motivo", "monto", "moneda"}) {
            var roto = delPacto(persona);
            roto.remove(campo);
            assertThatThrownBy(() -> llega(DEVUELTA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, roto.toString()))
                    .as("sin " + campo)
                    .isInstanceOf(RuntimeException.class);
        }
        assertThat(bandeja(persona)).isEmpty();
    }
}
