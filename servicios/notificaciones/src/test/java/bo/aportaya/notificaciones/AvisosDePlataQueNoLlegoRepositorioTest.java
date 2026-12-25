package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Cuando la plata no llega: que paso, donde esta y que corregir. */
class AvisosDePlataQueNoLlegoRepositorioTest extends BaseDeMovimientos {

    private static final String ENTREGA = "entregas.desembolso_rechazado";
    private static final String RECARGA = "nucleo_financiero.recarga_rechazada";

    private static String con(UUID persona, String ademas) {
        return "{\"usuarioId\":\"%s\",\"monto\":\"6000.00\",\"moneda\":\"BOB\",%s}".formatted(persona, ademas);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "CUENTA_INEXISTENTE, la cuenta no existe",
        "CUENTA_CERRADA, la cuenta está cerrada",
        "CUENTA_INACTIVA, la cuenta no recibe depósitos",
        "TITULAR_NO_COINCIDE, la cuenta no figura a tu nombre",
        "MONEDA_INCOMPATIBLE, la cuenta es de otra moneda",
        "UN_CODIGO_NUEVO, el banco no lo aceptó",
        "null, el banco no lo aceptó"
    })
    @DisplayName("la entrega que no se pudo enviar dice el motivo en palabras, que el dinero sigue ahi y que corregir")
    void entrega(String codigo, String motivo) {
        UUID persona = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        String cuerpo = con(persona, "\"codigoError\":\"" + codigo + "\"");

        llega(ENTREGA, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);
        llega(ENTREGA, UUID.randomUUID(), orden, DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("No pudimos enviar tu entrega |")
                .contains("6000.00 BOB: " + motivo + ".", "sigue guardado para vos", "tu cuenta de cobro")
                .doesNotContain(codigo);
    }

    @Test
    @DisplayName("la recarga que el banco no confirmo se avisa; la que cerro la persona y la de un negocio, no")
    void recarga() {
        UUID persona = fixtura.usuario();

        assertThat(llega(
                        RECARGA,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        DE_NOCHE,
                        con(persona, "\"cerradaPor\":\"TITULAR\"")))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
        assertThat(llega(
                        RECARGA,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        DE_NOCHE,
                        con(persona, "\"cerradaPor\":\"BANCO\"").replace(persona.toString(), "")))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
        assertThat(bandeja(persona)).isEmpty();

        llega(RECARGA, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, con(persona, "\"cerradaPor\":\"BANCO\""));

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Tu recarga no se confirmó |")
                .contains("no se sumó a tu saldo", "Si tu banco te descontó");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "PERSONA, El dinero está en tu billetera, a tu nombre",
        "NEGOCIO, El dinero está en el saldo del negocio, a nombre del negocio"
    })
    @DisplayName("el retiro fallido dice donde esta el dinero y que revisar")
    void retiro(String titular, String donde, String revisar) {
        UUID persona = fixtura.usuario();

        llega(
                "nucleo_financiero.retiro_rechazado",
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                dinero("usuarioId", persona).replace("PERSONA", titular));

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .contains(donde, "Revisá que la cuenta de destino esté activa y " + revisar, "pedilo de nuevo");
    }
}
