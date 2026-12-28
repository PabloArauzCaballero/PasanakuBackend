package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-02 y CU-134 · cada pedido de documentos se avisa, y una medida de cuenta ya decidida no se anuncia como abierta. */
class AvisosDeMedidaYDocumentosRepositorioTest extends BaseDeMovimientos {

    private static final String OBSERVADA = "cumplimiento.diligencia_observada";
    private static final String PROPUESTA = "identidad.medida_cuenta_propuesta";

    private Resultado llegaElMensaje(String tema, UUID evento, UUID agregado, UUID quien, String ademas) {
        var movimiento = MovimientosDeEnsayo.leerResolucion(
                tema,
                evento,
                agregado,
                DE_NOCHE.minus(Duration.ofDays(20)),
                "{\"usuarioId\":\"%s\"%s}".formatted(quien, ademas));
        return comoServicio(() -> movimientos.avisar(movimiento, sistema()));
    }

    @Test
    @DisplayName("cada pedido de documentos de la misma diligencia avisa; el mismo mensaje repetido, una sola vez")
    void cadaPedidoAvisa() {
        UUID quien = fixtura.usuario();
        UUID diligencia = UUID.randomUUID();
        UUID primero = UUID.randomUUID();

        assertThat(llegaElMensaje(OBSERVADA, primero, diligencia, quien, "")).isEqualTo(Resultado.AVISADO_TARDE);
        assertThat(llegaElMensaje(OBSERVADA, primero, diligencia, quien, "")).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(quien)).hasSize(1);

        assertThat(llegaElMensaje(OBSERVADA, UUID.randomUUID(), diligencia, quien, ""))
                .isEqualTo(Resultado.AVISADO_TARDE);
        assertThat(bandeja(quien)).hasSize(2);
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource(
            delimiter = '|',
            value = {
                "decidida | ,\"resultado\":\"CONFIRMADA\" | 1",
                "decidida | ,\"resultado\":\"DESESTIMADA\" | 1",
                "decidida | '' | 0",
                "revocada | '' | 1",
                "firme | '' | 1"
            })
    @DisplayName("si la medida ya se decidio, su apertura no se anuncia, aunque el evento no diga que se decidio")
    void yaDecidida(String paso, String ademas, int avisos) {
        UUID quien = fixtura.usuario();
        UUID expediente = UUID.randomUUID();

        llegaElMensaje("identidad.medida_cuenta_" + paso, UUID.randomUUID(), expediente, quien, ademas);

        assertThat(llegaElMensaje(PROPUESTA, UUID.randomUUID(), expediente, quien, ""))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(quien)).hasSize(avisos);
    }

    @Test
    @DisplayName("una medida abierta se anuncia aunque el mensaje sea viejo y aunque otra de esa persona ya se decidio")
    void laAbiertaSeAnuncia() {
        UUID quien = fixtura.usuario();
        llegaElMensaje("identidad.medida_cuenta_firme", UUID.randomUUID(), UUID.randomUUID(), quien, "");

        assertThat(llegaElMensaje(PROPUESTA, UUID.randomUUID(), UUID.randomUUID(), quien, ""))
                .isEqualTo(Resultado.AVISADO_TARDE);
        assertThat(bandeja(quien)).hasSize(2);
    }
}
