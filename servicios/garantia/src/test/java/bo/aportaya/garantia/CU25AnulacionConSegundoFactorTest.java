package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-25 · confirmar la anulacion exige el segundo factor atado a ese acto, expediente, importe y persona. */
class CU25AnulacionConSegundoFactorTest extends BaseDeAnulacion {

    @Test
    @DisplayName(
            "Dada una anulacion propuesta · Cuando se confirma sin firma o con la firma de otra cosa · Entonces AP-CU25-28 y no cambia nada")
    void firmasQueNoValen() {
        Caso c = sinAviso();
        Caso otro = sinAviso();
        var quien = operador();
        UUID propuesta = proponer(c, operador()).propuesta().propuestaId();
        int antes = eventosDelExpediente(c);

        for (String sinFirma : new String[] {null, "", "   ", "no-firmada"}) {
            rechazaCon(() -> confirmarCon(c, propuesta, sinFirma, quien), "AP-CU25-28");
        }
        Map<String, Object> cambios = Map.of(
                "iss",
                "otro",
                "aud",
                List.of("aportaya-entregas"),
                "sub",
                UUID.randomUUID().toString(),
                "proposito",
                "RETIRO",
                "acr",
                "pwd",
                "acto",
                "APROBAR_RETIRO",
                "recurso",
                otro.expedienteId().toString(),
                "monto",
                monto(c).add(new BigDecimal("0.01")).toPlainString(),
                "moneda",
                "USD",
                "exp",
                Instant.now().minusSeconds(1));
        cambios.forEach((reclamo, valor) -> {
            var mala = EvidenciasDePrueba.reclamos(quien.usuarioId(), c.expedienteId(), monto(c));
            mala.put(reclamo, valor);
            String token = evidencias.emitir(mala);
            rechazaCon(() -> confirmarCon(c, propuesta, token, quien), "AP-CU25-28");
        });

        assertThat(anulaciones(c)).isZero();
        assertThat(eventosDelExpediente(c)).isEqualTo(antes);
        assertThat(consultar(c, quien).propuesta().propuestaId()).isEqualTo(propuesta);
        assertThat(confirmar(c, propuesta, quien).anulado()).as("la buena vale").isTrue();
    }

    @Test
    @DisplayName(
            "Dada una firma ya usada · Cuando se repite · Entonces no anula dos veces ni sirve para otro expediente")
    void repetida() {
        Caso c = sinAviso();
        Caso otro = sinAviso();
        var quien = operador();
        UUID propuesta = proponer(c, operador()).propuesta().propuestaId();
        UUID otraPropuesta = proponer(otro, operador()).propuesta().propuestaId();
        String firma = evidencia(c, quien);

        confirmarCon(c, propuesta, firma, quien);

        assertThat(confirmarCon(c, propuesta, firma, quien).anulado()).isTrue();
        assertThat(anulaciones(c)).isEqualTo(1);
        assertThat(desestimados(c)).isEqualTo(1);
        rechazaCon(() -> confirmarCon(otro, otraPropuesta, firma, quien), "AP-CU25-28");
        assertThat(anulaciones(otro)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una anulacion por proponer · Cuando se propone y se rechaza · Entonces no se pide segundo factor")
    void sinFirmaParaProponerNiRechazar() {
        Caso c = sinAviso();
        UUID propuesta = proponer(c, operador()).propuesta().propuestaId();

        assertThat(rechazar(c, propuesta, operador()).propuesta()).isNull();
    }
}
