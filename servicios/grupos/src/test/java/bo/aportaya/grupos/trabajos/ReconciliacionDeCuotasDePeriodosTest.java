package bo.aportaya.grupos.trabajos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.ReconciliacionDeCuotas;
import bo.aportaya.grupos.aplicacion.ReconciliacionDeCuotas.Vuelta;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * R8-18 / R8-19 / R8-21 · el disparador de la reconciliacion de cuotas, sin base (doble declarado del caso de uso): la senal
 * de periodos incompletos, las consultas y la duracion medidas, el ultimo exito, que «aportes no contesto» o una falla dejan
 * la vuelta en ERROR, no en OK, y que una vuelta cortada por el plazo no cuenta como barrido completo.
 */
class ReconciliacionDeCuotasDePeriodosTest {

    private static final Instant AHORA = Instant.parse("2026-12-02T04:50:00Z");

    private static final class Doble extends ReconciliacionDeCuotas {
        private final Supplier<Vuelta> respuesta;
        String trazaEnElMdc;

        Doble(Supplier<Vuelta> respuesta) {
            super(null, null, 1, Duration.ZERO, Duration.ofSeconds(1));
            this.respuesta = respuesta;
        }

        @Override
        public Vuelta reconciliar(Traza traza) {
            trazaEnElMdc = MDC.get(ReconciliacionDeCuotasDePeriodos.CLAVE_TRAZA);
            return respuesta.get();
        }
    }

    private static double contador(SimpleMeterRegistry r, String nombre, String... etiquetas) {
        var c = r.find(ReconciliacionDeCuotasDePeriodos.METRICA + nombre)
                .tags(etiquetas)
                .counter();
        return c == null ? 0 : c.count();
    }

    private static double gauge(SimpleMeterRegistry r, String nombre) {
        return r.get(ReconciliacionDeCuotasDePeriodos.METRICA + nombre).gauge().value();
    }

    @Test
    @DisplayName(
            "una vuelta que encontro dos periodos incompletos y los re-aviso es OK: expone 2 en el gauge, cuenta consultas, "
                    + "re-avisos y confirmados, mide la duracion, fija el ultimo exito y deja la traza en el MDC solo mientras corre")
    void vueltaOkConHueco() {
        var metricas = new SimpleMeterRegistry();
        var doble = new Doble(() -> new Vuelta(10, 2, 2, 8, 0, false, Duration.ofMillis(40)));

        new ReconciliacionDeCuotasDePeriodos(doble, Reloj.fijo(AHORA), metricas).correr();

        assertThat(doble.trazaEnElMdc).isNotBlank();
        assertThat(MDC.get(ReconciliacionDeCuotasDePeriodos.CLAVE_TRAZA)).isNull();
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(gauge(metricas, ".periodos_abiertos_incompletos")).isEqualTo(2);
        assertThat(contador(metricas, ".consultas")).isEqualTo(10);
        assertThat(contador(metricas, ".reavisados")).isEqualTo(2);
        assertThat(contador(metricas, ".confirmados")).isEqualTo(8);
        var duracion = metricas.get(ReconciliacionDeCuotasDePeriodos.METRICA + ".duracion")
                .timer();
        assertThat(duracion.count()).isEqualTo(1);
        assertThat(duracion.totalTime(java.util.concurrent.TimeUnit.MILLISECONDS))
                .isEqualTo(40);
        assertThat(gauge(metricas, ".ultimo_exito_epoch_segundos")).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName(
            "R8-19: si aportes no contesto por algun periodo la vuelta es ERROR, cuenta los sin respuesta y no mueve el "
                    + "ultimo exito")
    void sinRespuestaEsError() {
        var metricas = new SimpleMeterRegistry();

        new ReconciliacionDeCuotasDePeriodos(
                        new Doble(() -> new Vuelta(5, 0, 0, 2, 3, false, Duration.ofMillis(10))),
                        Reloj.fijo(AHORA),
                        metricas)
                .correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isEqualTo(1);
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isZero();
        assertThat(contador(metricas, ".sin_respuesta")).isEqualTo(3);
        assertThat(gauge(metricas, ".ultimo_exito_epoch_segundos")).isZero();
    }

    @Test
    @DisplayName(
            "R8-21: una vuelta que el plazo corto no es ERROR pero tampoco barrido completo: se cuenta como cortada y no "
                    + "mueve el ultimo exito")
    void cortadaNoEsExito() {
        var metricas = new SimpleMeterRegistry();

        new ReconciliacionDeCuotasDePeriodos(
                        new Doble(() -> new Vuelta(7, 0, 0, 7, 0, true, Duration.ofMinutes(5))),
                        Reloj.fijo(AHORA),
                        metricas)
                .correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "cortada")).isEqualTo(1);
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isZero();
        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isZero();
        assertThat(contador(metricas, ".confirmados")).isEqualTo(7);
        assertThat(gauge(metricas, ".ultimo_exito_epoch_segundos")).isZero();
    }

    @Test
    @DisplayName("una falla (base caida) no se escapa del @Scheduled: vuelta ERROR, sin ultimo exito, MDC limpio")
    void fallaEsError() {
        var metricas = new SimpleMeterRegistry();

        new ReconciliacionDeCuotasDePeriodos(
                        new Doble(() -> {
                            throw new IllegalStateException("no termino");
                        }),
                        Reloj.fijo(AHORA),
                        metricas)
                .correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isEqualTo(1);
        assertThat(gauge(metricas, ".ultimo_exito_epoch_segundos")).isZero();
        assertThat(MDC.get(ReconciliacionDeCuotasDePeriodos.CLAVE_TRAZA)).isNull();
    }
}
