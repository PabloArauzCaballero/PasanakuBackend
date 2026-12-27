package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Condicion 120 con Kafka y PostgreSQL reales: el acceso se abre, se corta en segundos, y una baja que llega con la base caida
 * se aplica sola cuando vuelve. Broker propio: el grupo de consumo es el del servicio y otra prueba podria quedarse el tema.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class CU155AccesoQueSeQuitaKafkaTest extends BaseDeMiembrosKafka {

    @Test
    @DisplayName("cuadre con Kafka real: el alta abre los chats y la baja los cierra en menos de 5 segundos")
    void abreYCierra() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        conElServicio(kafka -> {
            assertThat(lee(socio, atiende)).isFalse();
            avisar(kafka, socio, atiende, true, 1);
            hasta("que lea (incluye unirse al grupo)", Duration.ofSeconds(60), () -> lee(socio, atiende));
            avisar(kafka, socio, atiende, false, 2);
            Duration tardo = hasta("que deje de leer", EN_SEGUNDOS, () -> !lee(socio, atiende));
            System.out.println("MEDIDO la baja cerro los chats en " + tardo.toMillis() + " ms");
        });
    }

    @Test
    @DisplayName(
            "rechaza perder una baja: con la base caida se reintenta sin tope y en orden, y al volver el acceso se corta solo")
    void conLaBaseCaida() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        UUID entra = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));

            paso.cortar();
            int cortes = paso.rechazados();
            avisar(kafka, socio, seVa, false, 2);
            avisar(kafka, socio, entra, true, 1);
            hasta("mas intentos que el tope comun", Duration.ofSeconds(60), () -> paso.rechazados() >= cortes + 8);
            assertThat(lee(socio, entra))
                    .as("el que venia detras espera su turno")
                    .isFalse();

            paso.volver();
            Duration tardo = hasta("que la baja se aplique sola", EN_SEGUNDOS, () -> !lee(socio, seVa));
            hasta("y despues el que venia detras", EN_SEGUNDOS, () -> lee(socio, entra));
            System.out.println("MEDIDO la base volvio y la baja se aplico en " + tardo.toMillis() + " ms");
        });
        assertThat(enLaColaMuerta()).as("nada se fue a la cola muerta").isEqualTo(antes);
        assertThatThrownBy(() -> cu155.bandeja(socio, null, false, 10, null, como(seVa)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("rechaza que un aviso ilegible trabe a los que siguen: va a la cola muerta")
    void elIlegibleNoTraba() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            kafka.send(TEMA, "k", "{}").join();
            avisar(kafka, socio, atiende, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, atiende));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes + 1);
    }
}
