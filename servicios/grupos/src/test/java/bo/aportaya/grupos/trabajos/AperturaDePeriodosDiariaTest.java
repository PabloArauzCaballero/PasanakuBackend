package bo.aportaya.grupos.trabajos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AperturaDePeriodos;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * R8-02 / R8-12 · el disparador de la apertura, sin base: con un doble del caso de uso (declarado) se observa lo que el
 * trabajo deja ver — la traza en el MDC mientras corre, los contadores de vueltas y aperturas, el ultimo exito — y que un
 * fallo no se escapa del {@code @Scheduled} ni pisa el ultimo exito.
 */
class AperturaDePeriodosDiariaTest {

    private static final Instant AHORA = Instant.parse("2026-12-02T04:05:00Z");

    /** Doble del caso de uso: ejecuta lo que se le diga y recuerda que traza vio en el MDC. */
    private static final class AperturaDoble extends AperturaDePeriodos {
        private final Function<Traza, List<UUID>> respuesta;
        String trazaEnElMdc;
        String trazaRecibida;

        AperturaDoble(Function<Traza, List<UUID>> respuesta) {
            super(
                    new Datos(DSL.using(SQLDialect.POSTGRES)),
                    new CalendarioDelGrupoRepositorio(),
                    Reloj.fijo(AHORA),
                    new Outbox("grupos"));
            this.respuesta = respuesta;
        }

        @Override
        public List<UUID> abrirLosDeHoy(Traza traza) {
            trazaEnElMdc = MDC.get(AperturaDePeriodosDiaria.CLAVE_TRAZA);
            trazaRecibida = traza.id();
            return respuesta.apply(traza);
        }
    }

    private static double contador(SimpleMeterRegistry r, String nombre, String... etiquetas) {
        var c = r.find(AperturaDePeriodosDiaria.METRICA + nombre)
                .tags(etiquetas)
                .counter();
        return c == null ? 0 : c.count();
    }

    private static double ultimoExito(SimpleMeterRegistry r) {
        return r.get(AperturaDePeriodosDiaria.METRICA + ".ultimo_exito_epoch_segundos")
                .gauge()
                .value();
    }

    @Test
    @DisplayName(
            "Dada una vuelta que abre dos periodos · Cuando corre · Entonces la traza esta en el MDC durante la vuelta "
                    + "y se limpia despues, suma una vuelta ok, dos aperturas y fija el ultimo exito")
    void vueltaConAperturas() {
        var metricas = new SimpleMeterRegistry();
        var doble = new AperturaDoble(t -> List.of(UUID.randomUUID(), UUID.randomUUID()));
        var trabajo = new AperturaDePeriodosDiaria(doble, Reloj.fijo(AHORA), metricas);

        trabajo.correr();

        assertThat(doble.trazaEnElMdc).isNotBlank().isEqualTo(doble.trazaRecibida);
        assertThat(MDC.get(AperturaDePeriodosDiaria.CLAVE_TRAZA)).isNull();
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(contador(metricas, ".abiertos")).isEqualTo(2);
        assertThat(ultimoExito(metricas)).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName(
            "Dada una vuelta que no abre nada · Cuando corre · Entonces igual cuenta como vuelta ok y fija el ultimo exito")
    void vueltaSinAperturas() {
        var metricas = new SimpleMeterRegistry();
        var trabajo = new AperturaDePeriodosDiaria(new AperturaDoble(t -> List.of()), Reloj.fijo(AHORA), metricas);

        trabajo.correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isEqualTo(1);
        assertThat(contador(metricas, ".abiertos")).isZero();
        assertThat(ultimoExito(metricas)).isEqualTo(AHORA.getEpochSecond());
    }

    @Test
    @DisplayName(
            "Dada una vuelta que falla · Cuando corre · Entonces no propaga la excepcion, cuenta una vuelta con error, "
                    + "no fija el ultimo exito y limpia el MDC")
    void vueltaQueFalla() {
        var metricas = new SimpleMeterRegistry();
        var trabajo = new AperturaDePeriodosDiaria(
                new AperturaDoble(t -> {
                    throw new IllegalStateException("la apertura no termino");
                }),
                Reloj.fijo(AHORA),
                metricas);

        trabajo.correr();

        assertThat(contador(metricas, ".vueltas", "resultado", "error")).isEqualTo(1);
        assertThat(contador(metricas, ".vueltas", "resultado", "ok")).isZero();
        assertThat(ultimoExito(metricas)).isZero();
        assertThat(MDC.get(AperturaDePeriodosDiaria.CLAVE_TRAZA)).isNull();
    }
}
