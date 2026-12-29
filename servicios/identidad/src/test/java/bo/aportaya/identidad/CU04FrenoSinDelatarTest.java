package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** CU-04 §2a · lo que el freno contesta no une datos de una persona, y los codigos malos tienen su tope. */
class CU04FrenoSinDelatarTest extends BaseDelFrenoDeIngreso {

    @Test
    @DisplayName("rechaza · un correo escrito de otra forma cuenta como el mismo, exista o no la cuenta")
    void elMismoCorreoDeOtraForma() {
        Persona ana = persona();
        String nadie = "nadie-" + UUID.randomUUID() + "@ejemplo.test";
        for (int i = 0; i < 20; i++) {
            entrar(ana.correo(), MALA, "ajeno-" + i, red(i), null);
            entrar(nadie, MALA, "ajeno-" + i, red(i), null);
        }
        for (String forma : List.of("%s", " %s ", "MAYUSCULAS")) {
            String deAna = "MAYUSCULAS".equals(forma)
                    ? ana.correo().toUpperCase(java.util.Locale.ROOT)
                    : forma.formatted(ana.correo());
            String deNadie =
                    "MAYUSCULAS".equals(forma) ? nadie.toUpperCase(java.util.Locale.ROOT) : forma.formatted(nadie);
            assertThat(loQueSeVe(entrar(deAna, MALA, "otro", red(50), null)))
                    .isEqualTo(loQueSeVe(entrar(deNadie, MALA, "otro", red(50), null)))
                    .startsWith("AP-CU04-03");
        }
    }

    @Test
    @DisplayName(
            "rechaza · pasado el techo con el telefono, preguntar con el correo no dice que son de la misma persona")
    void elTelefonoNoDelataAlCorreo() {
        Persona ana = persona();
        Persona eva = persona();
        for (int i = 0; i < 25; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        for (String codigo : new String[] {null, "000000"}) {
            assertThat(loQueSeVe(entrar(ana.correo(), MALA, "otro", red(60), codigo)))
                    .isEqualTo(loQueSeVe(entrar(eva.correo(), MALA, "otro", red(61), codigo)))
                    .isEqualTo(loQueSeVe(
                            entrar("nadie-" + UUID.randomUUID() + "@ejemplo.test", MALA, "otro", red(62), codigo)))
                    .startsWith("AP-CU04-01");
        }
        // Con la clave buena el codigo se exige igual, y a la duena se le dice.
        assertThat(loQueSeVe(entrar(ana.correo(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)))
                .startsWith("AP-CU04-03");
        Mockito.verify(factor)
                .emitir(Mockito.eq(ana.id()), Mockito.eq("CORREO"), Mockito.eq(ana.correo()), Mockito.anyString());
    }

    @Test
    @DisplayName(
            "rechaza · con la clave buena se evaluan diez codigos por dia entre todos los lugares; despues ni el bueno, y se responde igual")
    void diezCodigosPorDia() {
        Persona ana = persona();
        for (int i = 0; i < 20; i++) {
            entrar(ana.telefono(), MALA, "ajeno-" + i, red(i), null);
        }
        Mockito.when(factor.validar(ana.id(), "CORREO", "424242")).thenReturn(true);
        List<String> respuestas = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            respuestas.add(loQueSeVe(entrar(ana.telefono(), CLAVE_VIEJA, "muchos-" + i, red(100 + i), "000000")));
        }
        Mockito.verify(factor, Mockito.times(10)).validar(ana.id(), "CORREO", "000000");
        var elBueno = entrar(ana.telefono(), CLAVE_VIEJA, "muchos-x", red(400), "424242");
        assertThat(respuestas).containsOnly(loQueSeVe(elBueno));
        assertThat(elBueno.exitoso()).isFalse();
        // La duena sigue entrando desde el suyo, y al dia siguiente tambien desde uno nuevo.
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, "192.0.2.9", null)
                        .exitoso())
                .isTrue();
        avanzar(Duration.ofHours(25));
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "tel-nuevo", "203.0.113.5", null)
                        .exitoso())
                .isTrue();
    }
}
