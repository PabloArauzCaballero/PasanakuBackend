package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Condicion 120 · un cambio de acceso que no se puede aplicar, con Kafka y PostgreSQL reales.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class CU155CambioSinAplicarKafkaTest extends BaseDeMiembrosKafka {

    @Test
    @DisplayName("rechaza dejar el acceso si la baja no se pudo aplicar, sin demorar el aviso de otra persona")
    void bajaQueNoSeAplica() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        UUID entra = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));
            var falla = FallaDeEscritura.de("INSERT", seVa);
            try {
                avisar(kafka, socio, seVa, false, 2);
                avisar(kafka, socio, entra, true, 1);
                hasta("que el siguiente se aplique", Duration.ofSeconds(30), () -> lee(socio, entra));
                assertThat(lee(socio, seVa)).isFalse();
            } finally {
                falla.close();
            }
            avisar(kafka, socio, seVa, false, 2); // el reproceso
            avisar(kafka, socio, seVa, true, 3);
            hasta("que un alta posterior vuelva a abrir", EN_SEGUNDOS, () -> lee(socio, seVa));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("reintento sin tope de la baja que ni siquiera se puede marcar: se aplica sola al arreglarse")
    void bajaQueNoSePuedeMarcar() throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));
            var falla = FallaDeEscritura.de("INSERT OR UPDATE", seVa);
            try {
                avisar(kafka, socio, seVa, false, 2);
                java.util.concurrent.locks.LockSupport.parkNanos(
                        Duration.ofSeconds(3).toNanos());
            } finally {
                falla.close();
            }
            hasta("que la baja se aplique", Duration.ofSeconds(30), () -> !lee(socio, seVa));
        });
        assertThat(enLaColaMuerta()).isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza reabrir con un aviso viejo lo que quedo sin verificar, con fila previa y sin ella")
    void unAvisoViejoNoReabre() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID seVa = usuario();
        UUID sinFila = usuario();
        UUID testigo = usuario();
        long antes = contar();
        conElServicio(kafka -> {
            avisar(kafka, socio, seVa, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, seVa));
            var falla = FallaDeEscritura.de("INSERT", seVa);
            var otra = FallaDeEscritura.de("INSERT", sinFila, " AND NEW.activo");
            try {
                avisar(kafka, socio, seVa, false, 3);
                avisar(kafka, socio, sinFila, true, 2);
                hasta("los dos a la cola muerta", Duration.ofSeconds(30), () -> contar() == antes + 2);
                assertThat(lee(socio, seVa)).isFalse();
            } finally {
                otra.close();
                falla.close();
            }
            avisar(kafka, socio, seVa, true, 2); // viejo: llega tarde
            avisar(kafka, socio, sinFila, true, 1); // viejo, y no habia fila
            avisar(kafka, socio, testigo, true, 1);
            hasta("que lo posterior se aplique", Duration.ofSeconds(30), () -> lee(socio, testigo));
            assertThat(lee(socio, seVa)).isFalse();
            assertThat(lee(socio, sinFila)).isFalse();
            avisar(kafka, socio, sinFila, true, 2); // el reproceso
            hasta("que el reproceso abra", EN_SEGUNDOS, () -> lee(socio, sinFila));
        });
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0}")
    @org.junit.jupiter.params.provider.ValueSource(strings = {"VENTAS", "ROL_NUEVO"})
    @DisplayName("reintento sin tope de cualquier cambio que no se puede marcar, aunque venga activo o con otro rol")
    void sinMarcaSeInsiste(String rol) throws Exception {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID atiende = usuario();
        long antes = enLaColaMuerta();
        conElServicio(kafka -> {
            avisar(kafka, socio, atiende, true, 1);
            hasta("que lea", Duration.ofSeconds(60), () -> lee(socio, atiende));
            var falla = FallaDeEscritura.de("INSERT OR UPDATE", atiende);
            try {
                avisar(kafka, socio, atiende, rol, true, 2);
                java.util.concurrent.locks.LockSupport.parkNanos(
                        Duration.ofSeconds(3).toNanos());
            } finally {
                falla.close();
            }
            hasta("que deje de leer", Duration.ofSeconds(30), () -> !lee(socio, atiende));
        });
        // El rol conocido se aplica; el desconocido se marca y recien ahi va a la cola muerta.
        hasta("la cola muerta", Duration.ofSeconds(30), () -> contar() == antes + (rol.equals("VENTAS") ? 0 : 1));
    }

    @Test
    @DisplayName(
            "rechaza perder en silencio el aviso de una persona que no existe: va a la cola muerta y no traba al siguiente")
    void personaQueNoExiste() {
        UUID socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        UUID nadie = UUID.randomUUID();
        UUID testigo = usuario();
        long antes = contar();
        conElServicio(kafka -> {
            avisar(kafka, socio, nadie, true, 1);
            avisar(kafka, socio, testigo, true, 1);
            hasta("a la cola muerta", Duration.ofSeconds(60), () -> contar() == antes + 1);
            hasta("que el siguiente se aplique", Duration.ofSeconds(30), () -> lee(socio, testigo));
        });
    }

    private static long contar() {
        try {
            return enLaColaMuerta();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
