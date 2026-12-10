package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M14 · IDCU-FRAGIL-101 — el tope de fallidos no tiene carrera: N+1 ingresos paralelos
 * con clave erronea dejan la cuenta bloqueada tras EXACTAMENTE el tope. Hilos reales contra
 * PostgreSQL real. Datos sinteticos (regla 97.6).
 */
class CU04ConcurrenciaTest extends BaseDeCU04 {

    private static final int TOPE = 5;

    @Test
    @DisplayName(
            "Dadas 12 peticiones paralelas con clave errónea y tope 5 · Cuando terminan · Entonces hay exactamente un bloqueo, 5 fallidos que cuentan y el resto ve la cuenta bloqueada")
    void bloqueaTrasExactamenteElTope() throws Exception {
        String telefono = "+5917"
                + String.format("%07d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 10_000_000L));
        UUID usuario = participanteConCredencial(telefono);
        int peticiones = 12;
        ExecutorService pool = Executors.newFixedThreadPool(peticiones);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<ResultadoDeAutenticacion>> resultados = new ArrayList<>();
        for (int i = 0; i < peticiones; i++) {
            resultados.add(pool.submit(() -> {
                salida.await();
                var entrada = new EntradaAutenticacion(
                        telefono,
                        "clave-equivocada".toCharArray(),
                        "huella-" + telefono,
                        "ANDROID",
                        "127.0.0.1",
                        "prueba",
                        UUID.randomUUID().toString(),
                        Optional.empty(),
                        false,
                        Duration.ofHours(12));
                return transaccion.execute(
                        e -> cu04.ejecutar(entrada, new PoliticaDeIntentos(TOPE, Duration.ofMinutes(30))));
            }));
        }
        salida.countDown();
        for (var f : resultados) {
            assertThat(f.get().exitoso()).isFalse();
        }
        pool.shutdown();

        assertThat(dsl.fetchCount(
                        org.jooq.impl.DSL.table("identidad.bloqueo_cuenta"),
                        org.jooq.impl.DSL.field("usuario_id").eq(usuario)))
                .as("bloqueos creados")
                .isEqualTo(1);
        assertThat(contar(usuario, "DEMASIADOS_INTENTOS")).isEqualTo(1);
        assertThat(contar(usuario, "CREDENCIAL_INVALIDA")).isEqualTo(TOPE - 1);
        assertThat(contar(usuario, "CUENTA_BLOQUEADA")).isEqualTo(peticiones - TOPE);
    }

    private int contar(UUID usuario, String motivo) {
        return dsl.fetchCount(
                org.jooq.impl.DSL.table("identidad.intento_autenticacion"),
                org.jooq
                        .impl
                        .DSL
                        .field("usuario_id")
                        .eq(usuario)
                        .and(org.jooq.impl.DSL.field("motivo_fallo").eq(motivo)));
    }
}
