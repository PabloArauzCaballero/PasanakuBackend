package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.aportes.IdentidadDeEnsayo.Evidencia;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-21 · en las 24 horas que siguen a recuperar la clave se paga la cuota de un grupo en el que la persona ya estaba, y no la de
 * uno al que entro despues. {@code claveRecuperadaEn} (identidad) y {@code participaDesde} (grupos) son dobles de su contrato.
 */
class CU21CuotaTrasRecuperarLaClaveTest extends BaseDeCuotaConfirmada {

    private final Instant recuperada = Instant.now().minus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

    private void entroAlGrupo(Instant cuando) {
        when(grupos.admisibilidad(any(), any()))
                .thenReturn(Optional.of(
                        new HechosDeGrupos.Admisibilidad(true, true, Optional.empty(), Optional.ofNullable(cuando))));
    }

    private Http pagarEnLaEspera(UUID clave, Object claveRecuperadaEn) {
        return pagar(
                clave,
                identidad.firmar(
                        Evidencia.de(persona, huella(billetera, obligacion, "100.00", clave)),
                        Map.of("claveRecuperadaEn", claveRecuperadaEn)));
    }

    @Test
    @DisplayName("cuadre · en un grupo donde ya estaba, la cuota se paga una vez; repetirla devuelve el mismo pago")
    void grupoDeAntes() {
        entroAlGrupo(recuperada.minus(1, ChronoUnit.MILLIS));
        UUID clave = UUID.randomUUID();

        var pagada = pagarEnLaEspera(clave, recuperada.getEpochSecond());

        assertThat(pagada.estado()).as(pagada.json().toString()).isEqualTo(201);
        assertThat(pagarEnLaEspera(clave, recuperada.getEpochSecond()).estado()).isEqualTo(200);
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · si entro despues, en el mismo segundo, o grupos no dice cuando: AP-CU21-17 y no se cobra")
    void grupoDeDespues() {
        for (Instant entro : new Instant[] {recuperada.plusSeconds(60), recuperada, recuperada.plusMillis(700), null}) {
            entroAlGrupo(entro);
            var r = pagarEnLaEspera(UUID.randomUUID(), recuperada.getEpochSecond());
            assertThat(r.estado()).as("entro %s", entro).isEqualTo(422);
            assertThat(r.codigo()).as("entro %s", entro).isEqualTo("AP-CU21-17");
        }
        assertThat(pagos()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · si la hora de recuperacion viene ilegible no vale la confirmacion: AP-CU21-14 y no se cobra")
    void horaIlegible() {
        entroAlGrupo(recuperada.minus(300, ChronoUnit.DAYS));
        for (Object mala : new Object[] {"ayer", String.valueOf(recuperada.getEpochSecond()), 0, -5, 1.5, true}) {
            assertThat(pagarEnLaEspera(UUID.randomUUID(), mala).codigo())
                    .as("%s", mala)
                    .isEqualTo("AP-CU21-14");
        }
        assertThat(pagos()).isZero();
    }

    @Test
    @DisplayName("cuadre · fuera de la espera la fecha de ingreso no importa: se paga aunque grupos no la mande")
    void fueraDeLaEspera() {
        entroAlGrupo(null);
        UUID clave = UUID.randomUUID();

        assertThat(pagar(clave, confirmada(clave)).estado()).isEqualTo(201);
    }
}
