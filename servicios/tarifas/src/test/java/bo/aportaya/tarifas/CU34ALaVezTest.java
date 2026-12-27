package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CU-34 · dos personas sobre el mismo tarifario a la vez: ninguna operacion se cae por la otra. */
class CU34ALaVezTest extends BaseDeTarifas {

    private final java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
    private UUID uno;
    private ContextoSesion ctx;

    /** Rige la version 1, con un concepto. */
    @BeforeEach
    void rigeLaUno() {
        uno = fixtura.tarifarioBorrador("TAR-" + corto());
        fixtura.conceptoPorcentual(
                uno,
                fixtura.hechoGenerador("HECHO-" + corto()),
                null,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0010",
                null,
                null,
                false,
                false);
        fixtura.activar(uno);
        ctx = contextoDe(fixtura.usuario());
    }

    @AfterEach
    void limpiar() {
        hilos.shutdown();
        fixtura.limpiar();
    }

    @RepeatedTest(value = 10, name = "{displayName} · vez {currentRepetition}")
    @DisplayName("concurrencia: publicar la que sigue y poner en vigencia su base a la vez salen bien las dos")
    void publicarYPonerEnVigenciaLaBase() {
        UUID dos = publicada(uno, "REDUCCION", 0);
        var salida = new CountDownLatch(2);
        var publicar = aLaPar(salida, () -> publicada(dos, "REDUCCION", 0));
        var activar = aLaPar(salida, () -> transaccion
                .execute(t -> tarifarioCU.ponerVigente(dos, ctx))
                .tarifarioId());

        UUID tres = publicar.orTimeout(30, TimeUnit.SECONDS).join();
        activar.orTimeout(30, TimeUnit.SECONDS).join();
        assertThat(estado(uno)).isEqualTo("SUSTITUIDO");
        assertThat(estado(dos)).isEqualTo("VIGENTE");
        assertThat(estado(tres)).isEqualTo("EN_PREAVISO");
    }

    @Test
    @DisplayName("concurrencia: dos que corrigen y avisan la misma version van de a uno, y la segunda se entera")
    void corregirYAvisarDeADos() throws Exception {
        UUID dos = publicada(uno, "REDUCCION", 0);
        dslFixtura.execute("UPDATE catalogo.tarifario SET estado = 'BORRADOR' WHERE id = ?", dos);
        String[] avisar = {
            "UPDATE tarifas.cambio_tarifario SET fecha_aviso = now() WHERE tarifario_nuevo_id = '%s'".formatted(dos),
            "UPDATE catalogo.tarifario SET estado = 'EN_PREAVISO' WHERE id = '%s'".formatted(dos)
        };
        var segunda = transaccionDelDueno.execute(t -> {
            dslFixtura.execute("INSERT INTO tarifas.regla_tarifa %s".formatted(tramo(1, dos)));
            var otra = CompletableFuture.supplyAsync(() -> rechazaLaBase(
                    "INSERT INTO tarifas.regla_tarifa %s; %s; %s".formatted(tramo(2, dos), avisar[0], avisar[1])));
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") == 0) {
                assertThat(System.nanoTime()).as("la segunda espera").isLessThan(limite);
                java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
            }
            dslFixtura.execute(avisar[0]);
            dslFixtura.execute(avisar[1]);
            return otra;
        });
        assertThat(segunda.get(30, TimeUnit.SECONDS)).contains("R-TAR-02");
        assertThat(estado(dos)).isEqualTo("EN_PREAVISO");
    }

    private String tramo(int orden, UUID version) {
        return """
               (concepto_tarifa_id, orden, condicion, valor_fijo, vigente_desde)
               SELECT id, %d, '{}'::jsonb, 1, now() FROM tarifas.concepto_tarifa WHERE tarifario_id = '%s'
               """
                .formatted(orden, version);
    }

    /** Arranca cuando la otra tambien esta lista. */
    private CompletableFuture<UUID> aLaPar(CountDownLatch salida, java.util.function.Supplier<UUID> operacion) {
        return CompletableFuture.supplyAsync(
                () -> {
                    salida.countDown();
                    try {
                        assertThat(salida.await(20, TimeUnit.SECONDS)).isTrue();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                    return operacion.get();
                },
                hilos);
    }

    private String estado(UUID version) {
        return dslFixtura
                .fetchOne("SELECT estado FROM catalogo.tarifario WHERE id = ?", version)
                .get(0, String.class);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID publicada(UUID base, String tipoCambio, int dias) {
        var entrada = new EntradaPublicacion(
                base,
                "Version nueva",
                tipoCambio,
                dias,
                ctx.usuarioId(),
                "ACTA-1",
                "https://aportaya.test/v",
                "b".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                BigDecimal.ZERO,
                0);
        return transaccion.execute(t -> tarifarioCU.publicar(entrada, ctx)).tarifarioNuevoId();
    }
}
