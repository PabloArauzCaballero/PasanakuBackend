package bo.aportaya.grupos.trabajos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.infraestructura.RetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.function.IntSupplier;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * H3.S4.M4 · el disparador de la liquidacion de retiros, sin base: con un doble del caso de uso (declarado) se observa
 * lo que el trabajo deja ver — la traza en el MDC, los contadores y el ultimo exito — y que un fallo no se escapa del
 * {@code @Scheduled} ni pisa el ultimo exito. La liquidacion en si, contra Postgres real, esta en {@code CU65Test}.
 */
class LiquidacionDeRetirosAlCierreDiariaTest {

    private static final Instant AHORA = Instant.parse("2026-12-10T04:05:00Z");

    private static final class RetirarseDoble extends CU65Retirarse {
        private final IntSupplier respuesta;
        String trazaEnElMdc;

        RetirarseDoble(IntSupplier respuesta) {
            super(
                    new Datos(DSL.using(SQLDialect.POSTGRES)),
                    new RetiroRepositorio(),
                    new Outbox("grupos"),
                    Reloj.fijo(AHORA));
            this.respuesta = respuesta;
        }

        @Override
        public int liquidarAlCierre(int limite, ContextoSesion ctx) {
            trazaEnElMdc = MDC.get(LiquidacionDeRetirosAlCierreDiaria.CLAVE_TRAZA);
            return respuesta.getAsInt();
        }
    }

    private static double contador(SimpleMeterRegistry r, String nombre, String... etiquetas) {
        var c = r.find(LiquidacionDeRetirosAlCierreDiaria.METRICA + nombre)
                .tags(etiquetas)
                .counter();
        return c == null ? 0 : c.count();
    }

    private static double ultimoExito(SimpleMeterRegistry r) {
        return r.get(LiquidacionDeRetirosAlCierreDiaria.METRICA + ".ultimo_exito_epoch_segundos")
                .gauge()
                .value();
    }

    @Test
    @DisplayName(
            "Correcto · una vuelta que salda dos retiros: traza en el MDC, se limpia, cuenta 2 y fija el ultimo exito")
    void vueltaConRetiros() {
        var metricas = new SimpleMeterRegistry();
        var doble = new RetirarseDoble(() -> 2);
        var trabajo = new LiquidacionDeRetirosAlCierreDiaria(doble, Reloj.fijo(AHORA), metricas, 100);

        trabajo.correr();

        assertThat(doble.trazaEnElMdc).isNotBlank();
        assertThat(MDC.get(LiquidacionDeRetirosAlCierreDiaria.CLAVE_TRAZA)).isNull();
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(contador(metricas, ".liquidados")).isEqualTo(2);
        assertThat(ultimoExito(metricas)).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName("Limite · una vuelta sin nada que saldar igual cuenta como ok y fija el ultimo exito")
    void vueltaSinRetiros() {
        var metricas = new SimpleMeterRegistry();
        var trabajo =
                new LiquidacionDeRetirosAlCierreDiaria(new RetirarseDoble(() -> 0), Reloj.fijo(AHORA), metricas, 100);

        trabajo.correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(contador(metricas, ".liquidados")).isZero();
        assertThat(ultimoExito(metricas)).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName("Invalido · si el caso de uso falla, la vuelta cuenta error, no se escapa y no pisa el ultimo exito")
    void vueltaQueFalla() {
        var metricas = new SimpleMeterRegistry();
        var trabajo = new LiquidacionDeRetirosAlCierreDiaria(
                new RetirarseDoble(() -> {
                    throw new IllegalStateException("base caida");
                }),
                Reloj.fijo(AHORA),
                metricas,
                100);

        trabajo.correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isEqualTo(1);
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isZero();
        assertThat(ultimoExito(metricas)).isZero();
        assertThat(MDC.get(LiquidacionDeRetirosAlCierreDiaria.CLAVE_TRAZA)).isNull();
    }
}
