package bo.aportaya.aportes.trabajos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.consumo.RelecturaDePeriodosAbiertosKafka;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * R8-13 · el disparador de la reconciliacion, sin base ni broker (dobles declarados): traza en el MDC durante la vuelta,
 * contadores, ultimo exito, y que un fallo de la relectura no se escapa del {@code @Scheduled} ni pisa el ultimo exito.
 */
class ReconciliacionDePeriodosAbiertosTest {

    private static final Instant AHORA = Instant.parse("2026-12-02T04:35:00Z");

    private static final class RelecturaDoble extends RelecturaDePeriodosAbiertosKafka {
        private final RuntimeException fallo;
        String trazaEnElMdc;

        RelecturaDoble(RuntimeException fallo) {
            super(() -> null);
            this.fallo = fallo;
        }

        @Override
        public List<ConsumerRecord<String, String>> desdeElPrincipio(Duration plazo) {
            trazaEnElMdc = MDC.get(ReconciliacionDePeriodosAbiertos.CLAVE_TRAZA);
            if (fallo != null) throw fallo;
            return List.of();
        }
    }

    private static CU21AbrirCuotaDelPeriodo sinUso() {
        return new CU21AbrirCuotaDelPeriodo(
                new Datos(DSL.using(SQLDialect.POSTGRES)),
                new Consumidos("aportes"),
                new GenerarObligacionesDelPeriodo(null, null));
    }

    private static double contador(SimpleMeterRegistry r, String nombre, String... etiquetas) {
        var c = r.find(ReconciliacionDePeriodosAbiertos.METRICA + nombre)
                .tags(etiquetas)
                .counter();
        return c == null ? 0 : c.count();
    }

    private static double ultimoExito(SimpleMeterRegistry r) {
        return r.get(ReconciliacionDePeriodosAbiertos.METRICA + ".ultimo_exito_epoch_segundos")
                .gauge()
                .value();
    }

    @Test
    @DisplayName(
            "una vuelta sin nada pendiente cuenta como ok, fija el ultimo exito y deja la traza en el MDC solo mientras corre")
    void vueltaOk() {
        var metricas = new SimpleMeterRegistry();
        var relectura = new RelecturaDoble(null);
        var trabajo = new ReconciliacionDePeriodosAbiertos(
                relectura, sinUso(), Reloj.fijo(AHORA), metricas, Duration.ofSeconds(5));

        trabajo.correr();

        assertThat(relectura.trazaEnElMdc).isNotBlank();
        assertThat(MDC.get(ReconciliacionDePeriodosAbiertos.CLAVE_TRAZA)).isNull();
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(ultimoExito(metricas)).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName(
            "una relectura que falla no propaga la excepcion, cuenta una vuelta con error y no fija el ultimo exito")
    void vueltaQueFalla() {
        var metricas = new SimpleMeterRegistry();
        var trabajo = new ReconciliacionDePeriodosAbiertos(
                new RelecturaDoble(new IllegalStateException("no llego al final")),
                sinUso(),
                Reloj.fijo(AHORA),
                metricas,
                Duration.ofSeconds(5));

        trabajo.correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isEqualTo(1);
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isZero();
        assertThat(ultimoExito(metricas)).isZero();
        assertThat(MDC.get(ReconciliacionDePeriodosAbiertos.CLAVE_TRAZA)).isNull();
    }
}
