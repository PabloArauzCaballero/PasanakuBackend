package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoDeCobroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-11 · varios envios a la vez del primer retiro hacia una cuenta: todos copian el mismo destino y ninguno falla. La tabla
 * tiene DOS unicos (el id, y persona + huella) y {@code ON CONFLICT (id)} solo cubre uno: sin turnarse, cada tanto uno
 * recibia un 409 de la base.
 */
class CU11MismaCuentaALaVezTest extends BaseDeBilletera {

    private static final int ENVIOS = 8;
    private static final int RONDAS = 250;
    private static final ExecutorService HILOS = Executors.newFixedThreadPool(ENVIOS);

    private final DestinoDeCobroRepositorio destinos = new DestinoDeCobroRepositorio();

    @AfterAll
    static void cerrar() {
        HILOS.shutdownNow();
    }

    private static Cuenta cuenta() {
        return new Cuenta(UUID.randomUUID(), "Banco Sintetico", "****4321", "BOB", "VERIFICADA", Optional.empty());
    }

    private boolean espejar(UUID persona, Cuenta cuenta) {
        return Boolean.TRUE.equals(transaccion.execute(t -> new Datos(dsl).conContexto(contextoDe(persona), d -> {
            d.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return destinos.espejar(d, persona, cuenta, OffsetDateTime.now(ZoneOffset.UTC));
        })));
    }

    private int copias(Cuenta cuenta) {
        return contar("SELECT count(*)::int FROM nucleo_financiero.instrumento_fondeo WHERE id = ?", cuenta.id());
    }

    @Test
    @DisplayName(
            "concurrencia: 250 cuentas nuevas, ocho envios juntos a cada una: ninguno falla y queda una sola copia")
    void ochoALaVez() throws Exception {
        UUID persona = fixtura.usuario();
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            var nueva = cuenta();
            var juntos = new CyclicBarrier(ENVIOS);
            var tareas = new ArrayList<Callable<Boolean>>();
            for (int i = 0; i < ENVIOS; i++) {
                tareas.add(() -> {
                    juntos.await();
                    return espejar(persona, nueva);
                });
            }
            for (var f : HILOS.invokeAll(tareas)) {
                assertThat(f.get()).as("ronda %s", ronda).isTrue();
            }
            assertThat(copias(nueva)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("rechaza: la cuenta que ya es de otra persona no se pisa, tampoco si las dos la piden a la vez")
    void laAjenaNoSePisa() throws Exception {
        UUID una = fixtura.usuario();
        UUID otra = fixtura.usuario();
        for (int ronda = 0; ronda < 50; ronda++) {
            var disputada = cuenta();
            var juntos = new CyclicBarrier(2);
            var tareas = new ArrayList<Callable<Boolean>>();
            for (UUID quien : new UUID[] {una, otra}) {
                tareas.add(() -> {
                    juntos.await();
                    return espejar(quien, disputada);
                });
            }
            var resultados = new ArrayList<Boolean>();
            for (var f : HILOS.invokeAll(tareas)) {
                resultados.add(f.get());
            }
            assertThat(resultados).containsExactlyInAnyOrder(true, false);
            assertThat(copias(disputada)).isEqualTo(1);
        }
    }
}
