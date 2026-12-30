package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-04 §2a · un mismo origen que prueba una clave en muchas cuentas. Con {@code svc_identidad} y PostgreSQL real. */
class CU04TopePorOrigenTest extends BaseDelFrenoDeIngreso {

    private static final int TOPE = 100;

    private void rociar(String red, int veces) {
        for (int i = 0; i < veces; i++) {
            entrar(TelefonosDePrueba.unico(), MALA, "rocio-" + i, red, null);
        }
    }

    @Test
    @DisplayName(
            "Dado un origen que probo una clave en 100 cuentas · Cuando acierta en la siguiente desde un telefono nuevo · Entonces no entra, y se le contesta lo mismo que a una clave mala")
    void unaClaveEnMuchasCuentas() {
        Persona ana = persona();
        String red = "198.18.7.7";
        rociar(red, TOPE - 1);
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "nuevo-1", red, null).exitoso())
                .as("por debajo del tope todavia se mira la clave")
                .isTrue();

        Persona eva = persona();
        rociar(red, 1);
        var buena = entrar(eva.telefono(), CLAVE_VIEJA, "nuevo-2", red, null);
        var mala = entrar(eva.telefono(), MALA, "nuevo-3", red, null);

        assertThat(loQueSeVe(buena)).isEqualTo(loQueSeVe(mala)).startsWith("AP-CU04-01");
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.intento_autenticacion WHERE usuario_id = ? AND motivo_fallo = 'EN_ESPERA'",
                        eva.id()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un origen que llego a su tope · Cuando la duena entra desde otra red, desde su telefono conocido o una hora despues · Entonces entra")
    void loQueNoSeFrena() {
        Persona ana = persona();
        String red = "2001:db8:77:1::5";
        rociar(red, TOPE);

        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "otro", "2001:db8:77:1:ffff::1", null)
                        .exitoso())
                .as("la misma red IPv6 /64 es el mismo origen")
                .isFalse();
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "otro-2", "2001:db8:77:2::1", null)
                        .exitoso())
                .as("otra red")
                .isTrue();
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, CONOCIDO, red, null).exitoso())
                .as("su telefono conocido")
                .isTrue();
        avanzar(Duration.ofHours(1).plusSeconds(1));
        assertThat(entrar(ana.telefono(), CLAVE_VIEJA, "otro-3", red, null).exitoso())
                .isTrue();
    }
}
