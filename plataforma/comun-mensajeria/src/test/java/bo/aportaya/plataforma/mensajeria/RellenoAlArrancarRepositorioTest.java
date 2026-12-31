package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * El relleno de indicadores del arranque no puede retener el «listo» del servicio (en TEST tardaba minutos y el
 * despliegue se daba por fallido). Arranca una aplicacion de verdad con la auto-configuracion de mensajeria y un
 * calculador que no termina hasta que la prueba lo suelta. PostgreSQL real.
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
@ExtendWith(OutputCaptureExtension.class)
class RellenoAlArrancarRepositorioTest extends BaseDePruebaMensajeria {

    private static final CountDownLatch[] ENTRO = new CountDownLatch[1];
    private static final CountDownLatch[] SOLTAR = new CountDownLatch[1];
    private static final AtomicInteger PEDIDOS = new AtomicInteger();
    private static final AtomicBoolean SORDO = new AtomicBoolean();

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(ConfiguracionMensajeria.class)
    static class Aplicacion {
        @Bean
        DataSource dataSource() {
            var c = BaseDePrueba.contenedor();
            return new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        }

        @Bean
        PlatformTransactionManager transacciones(DataSource fuente) {
            return new DataSourceTransactionManager(fuente);
        }

        @Bean
        DSLContext contextoDeDatos(DataSource fuente) {
            return DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        }

        @Bean
        Datos datos(DSLContext dsl) {
            return new Datos(dsl);
        }

        @Bean
        MeterRegistry metricas() {
            return new SimpleMeterRegistry();
        }

        @Bean
        Outbox outbox() {
            return new Outbox(ESQUEMA);
        }

        @Bean
        Reloj reloj() {
            return Reloj.fijo(Instant.parse("2026-10-16T16:00:00Z"));
        }

        @Bean
        CalculadorDeIndicadores lento() {
            return (dsl, periodo) -> {
                PEDIDOS.incrementAndGet();
                ENTRO[0].countDown();
                if (SORDO.get()) {
                    // Como una consulta en curso: la interrupcion no la corta.
                    var soltar = SOLTAR[0];
                    hasta(() -> soltar.getCount() == 0);
                } else {
                    esperar(SOLTAR[0], 20);
                }
                return List.of();
            };
        }
    }

    private static boolean esperar(CountDownLatch senal, int segundos) {
        try {
            return senal.await(segundos, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private final CountDownLatch listo = new CountDownLatch(1);
    private CompletableFuture<ConfigurableApplicationContext> arranque;

    private void arrancar() {
        ENTRO[0] = new CountDownLatch(1);
        SOLTAR[0] = new CountDownLatch(1);
        PEDIDOS.set(0);
        var aplicacion = new SpringApplication(Aplicacion.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        aplicacion.addListeners((ApplicationListener<AvailabilityChangeEvent<?>>) evento -> {
            if (evento.getState() == ReadinessState.ACCEPTING_TRAFFIC) {
                listo.countDown();
            }
        });
        arranque = CompletableFuture.supplyAsync(() -> aplicacion.run(
                "--aportaya.esquema=" + ESQUEMA,
                "--aportaya.outbox.habilitado=false",
                "--aportaya.indicadores.relleno.dias=1",
                "--aportaya.indicadores.relleno.meses=1"));
    }

    @AfterEach
    void cerrar() {
        SORDO.set(false);
        if (arranque != null) {
            SOLTAR[0].countDown();
            arranque.join().close();
        }
        dsl.execute("DELETE FROM nucleo_financiero.shedlock WHERE name = 'indicadores-diarios'");
    }

    @Test
    @DisplayName("el servicio queda listo mientras el relleno sigue corriendo, y el disparo diario no corre encima")
    void listoSinEsperar() {
        arrancar();
        assertThat(esperar(ENTRO[0], 20)).isTrue();

        assertThat(esperar(listo, 5)).as("listo con el relleno a medias").isTrue();

        arranque.join().getBean(PublicacionDeIndicadores.class).diario();
        assertThat(PEDIDOS).as("con el relleno corriendo, el diario no calcula").hasValue(1);
    }

    @Test
    @DisplayName("al apagar termina el periodo en curso y no empieza el siguiente")
    void seDetiene() {
        arrancar();
        assertThat(esperar(ENTRO[0], 20)).isTrue();
        assertThat(esperar(listo, 5)).isTrue();
        var contexto = arranque.join();

        var relleno = contexto.getBean(RellenoAlArrancar.class);

        var cierre = CompletableFuture.runAsync(contexto::close);
        hasta(() -> !relleno.isRunning());
        SOLTAR[0].countDown();
        cierre.join();

        assertThat(PEDIDOS).hasValue(1);
        assertThat(Thread.getAllStackTraces().keySet())
                .noneMatch(h -> h.getName().equals("relleno-de-indicadores") && h.isAlive());
    }

    @Test
    @DisplayName("un periodo que no termina no retiene el apagado mas alla de lo que da Docker, y suelta el candado")
    void noRetieneElApagado() {
        SORDO.set(true);
        arrancar();
        assertThat(esperar(ENTRO[0], 20)).isTrue();
        assertThat(esperar(listo, 5)).isTrue();
        var contexto = arranque.join();

        var desde = System.nanoTime();
        contexto.close();

        assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(Duration.ofSeconds(10));
        assertThat(tomarElCandado())
                .as("el candado quedo libre")
                .isPresent()
                .get()
                .satisfies(SimpleLock::unlock);
    }

    @Test
    @DisplayName("con el candado tomado no rellena y lo avisa en el log")
    void candadoTomadoAvisa(CapturedOutput salida) {
        var ajeno = tomarElCandado().orElseThrow();
        try {
            arrancar();
            arranque.join();
            hasta(() -> salida.getOut().contains("relleno de indicadores NO hecho"));
            assertThat(PEDIDOS).hasValue(0);
        } finally {
            ajeno.unlock();
        }
    }

    @Test
    @DisplayName("el disparo diario no cubre lo que el relleno: por eso saltearlo se avisa")
    void elDiarioNoCubreElRelleno() {
        var hoy = java.time.LocalDate.parse("2026-10-16");
        assertThat(PeriodoDeTablero.cerradosEnLosUltimos(PublicacionDeIndicadores.DIAS_QUE_RECUPERA, hoy))
                .extracting(PeriodoDeTablero::codigo)
                .doesNotContain("2026-08");
        assertThat(PeriodoDeTablero.relleno(hoy, 13, 35))
                .extracting(PeriodoDeTablero::codigo)
                .contains("2026-08");
    }

    private static Optional<SimpleLock> tomarElCandado() {
        var c = BaseDePrueba.contenedor();
        var fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(fuente))
                        .withTableName(ESQUEMA + ".shedlock")
                        .build())
                .lock(new LockConfiguration(
                        Instant.now(), PublicacionDeIndicadores.CANDADO, Duration.ofMinutes(1), Duration.ZERO));
    }

    private static void hasta(BooleanSupplier condicion) {
        var limite = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!condicion.getAsBoolean() && System.nanoTime() < limite) {
            LockSupport.parkNanos(20_000_000);
        }
        assertThat(condicion.getAsBoolean()).isTrue();
    }

    /** Lo que el calculador fijo pide al rellenar un dia y un mes: dos periodos. */
    @Test
    @DisplayName("sin nada que lo interrumpa, calcula cada periodo pedido una sola vez")
    void unaVezCadaPeriodo() {
        arrancar();
        SOLTAR[0].countDown();
        arranque.join();
        var esperados = PeriodoDeTablero.relleno(
                        Reloj.fijo(Instant.parse("2026-10-16T16:00:00Z")).hoy(), 1, 1)
                .size();
        hasta(() -> PEDIDOS.get() >= esperados);
        assertThat(PEDIDOS).hasValue(esperados);
    }
}
