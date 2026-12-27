package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.LimiteDeEnvio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-160 con la cuenta suspendida (CU-134), contra PostgreSQL real. El tope de prueba es de 2 casos en 24 horas. */
class CU160CuentaSuspendidaTest extends BaseDeSoporte {

    private boolean marca(UUID ticket, UUID operador) {
        return bandeja.ver(ticket, IP, como(operador)).cuentaSuspendida();
    }

    private void llegaAlTope(UUID persona) {
        assertThatThrownBy(() -> ticketDe(persona)).isInstanceOfSatisfying(LimiteDeEnvio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU160-09");
            assertThat(e.reintentarEn()).isBetween(Duration.ofSeconds(1), Duration.ofHours(24));
        });
    }

    @Test
    @DisplayName(
            "Dada una persona con la cuenta suspendida que ya abrió el máximo de casos del día · Cuando abre otro · Entonces recibe 429 AP-CU160-09 y puede seguir contestando los que tiene")
    void topeDelDia() {
        UUID persona = usuario();
        suspendida = true;
        UUID primero = ticketDe(persona);
        reloj.avanzar(Duration.ofHours(1));
        ticketDe(persona);

        llegaAlTope(persona);

        assertThat(escribe(primero, Lado.PERSONA, persona, "Sigo esperando.").secuencia())
                .isEqualTo(2);
        // Cerrar uno no regala otro: cuentan los abiertos en el dia, no los que siguen vivos.
        pedir.cerrar(primero, como(persona));
        llegaAlTope(persona);
        // Limite: a las 24 horas del primero se libera uno, y solo uno.
        reloj.avanzar(Duration.ofHours(23).minusSeconds(1));
        llegaAlTope(persona);
        reloj.avanzar(Duration.ofSeconds(1));
        ticketDe(persona);
        llegaAlTope(persona);
    }

    @Test
    @DisplayName("rechaza · sin la cuenta suspendida no hay tope por dia, solo el de casos sin cerrar (AP-CU160-01)")
    void sinSuspension() {
        UUID persona = usuario();
        for (int i = 0; i < 3; i++) {
            ticketDe(persona);
        }
        assertThatThrownBy(() -> ticketDe(persona)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU160-01"));
    }

    @Test
    @DisplayName("concurrencia · seis casos a la vez con la cuenta suspendida: entran dos")
    void aLaVez() throws Exception {
        UUID persona = usuario();
        suspendida = true;
        var intentos = new ArrayList<Callable<Boolean>>();
        for (int i = 0; i < 6; i++) {
            intentos.add(() -> {
                try {
                    ticketDe(persona);
                    return true;
                } catch (LimiteDeEnvio tope) {
                    return false;
                }
            });
        }
        int entraron = 0;
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(intentos)) {
                entraron += f.get() ? 1 : 0;
            }
        }
        assertThat(entraron).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dada una persona que escribe en su caso con la cuenta suspendida · Cuando un operador abre ese caso · Entonces ve que la cuenta está suspendida y la persona no recibe esa marca")
    void laMarca() {
        UUID persona = usuario();
        UUID operador = usuario();
        UUID ticket = tomadoPor(persona, operador);
        assertThat(marca(ticket, operador)).isFalse();

        // Se marca al leer, aunque no escriba.
        suspendida = true;
        conversar.leer(ticket, Lado.PERSONA, 1, como(persona));
        assertThat(marca(ticket, operador)).isTrue();

        // Lo que haga el operador no la toca, ni al leer ni al contestar.
        suspendida = false;
        escribe(ticket, Lado.SOPORTE, operador, "Hola, te leo.");
        conversar.leer(ticket, Lado.SOPORTE, 2, como(operador));
        assertThat(marca(ticket, operador)).isTrue();

        // Vuelve con la cuenta normal: la marca se va; y vuelve si escribe suspendida.
        escribe(ticket, Lado.PERSONA, persona, "Gracias.");
        assertThat(marca(ticket, operador)).isFalse();
        suspendida = true;
        escribe(ticket, Lado.PERSONA, persona, "Me la suspendieron de nuevo.");
        assertThat(marca(ticket, operador)).isTrue();
        assertThat(pedir.ver(ticket, como(persona)).toString()).doesNotContainIgnoringCase("suspendida");
    }

    @Test
    @DisplayName("rechaza · con la cuenta suspendida el caso ajeno sigue siendo 404 y no se marca")
    void ajeno() {
        UUID duena = usuario();
        UUID operador = usuario();
        UUID ticket = tomadoPor(duena, operador);
        UUID otra = usuario();
        suspendida = true;

        assertThatThrownBy(() -> pedir.ver(ticket, como(otra))).isNotNull();
        assertThatThrownBy(() -> conversar.leer(ticket, Lado.PERSONA, 1, como(otra)))
                .isNotNull();
        assertThatThrownBy(() -> escribe(ticket, Lado.PERSONA, otra, "hola")).isNotNull();

        assertThat(marca(ticket, operador)).isFalse();
    }
}
