package bo.aportaya.garantia.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.SolvenciaDelFondo.Estado;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * F3.S3.M7 · metrica de solvencia del fondo con alerta. El mayor es un DOBLE declarado (regla 65, puerto
 * {@link SaldoDelFondoEnElMayor}); el umbral (500.00 BOB) es del perfil SINTETICO de pruebas, no una propuesta.
 * Tres niveles: correcto (sobre el umbral: sin alerta; bajo el umbral: alerta con el faltante), limite (saldo igual al
 * umbral: sin alerta; cero: alerta) e invalido (el mayor no responde: no verificable, nunca solvente; moneda distinta;
 * saldo negativo; umbral en porcentaje).
 */
class EvaluarSolvenciaDelFondoTest {

    private static final UUID GRUPO = UUID.fromString("00000000-0000-0000-0000-00000000f0f0");

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static void conMayor(
            Supplier<Optional<Dinero>> respuesta, java.util.function.Consumer<EvaluarSolvenciaDelFondo> prueba) {
        new ApplicationContextRunner()
                .withUserConfiguration(ParametrosDelModeloA.class, EvaluarSolvenciaDelFondo.class)
                .withBean(SaldoDelFondoEnElMayor.class, () -> (g, m) -> respuesta.get())
                .withPropertyValues("aportaya.modelo-a.habilitado=true")
                .withInitializer(c -> {
                    c.getEnvironment().setActiveProfiles("modelo-a-sintetico");
                    ConfigDataEnvironmentPostProcessor.applyTo(c.getEnvironment());
                })
                .run(ctx -> prueba.accept(ctx.getBean(EvaluarSolvenciaDelFondo.class)));
    }

    @Test
    @DisplayName("correcto: saldo sobre el umbral → solvente; saldo bajo el umbral → alerta con lo que falta")
    void correcto() {
        conMayor(
                () -> Optional.of(bob("800.00")),
                e -> assertThat(e.evaluar(GRUPO).estado()).isEqualTo(Estado.SOLVENTE));
        conMayor(() -> Optional.of(bob("499.99")), e -> {
            var r = e.evaluar(GRUPO);
            assertThat(r.hayAlerta()).isTrue();
            assertThat(r.faltante()).contains(bob("0.01"));
        });
    }

    @Test
    @DisplayName("limite: saldo igual al umbral → sin alerta; saldo cero → alerta por el umbral completo")
    void limite() {
        conMayor(
                () -> Optional.of(bob("500.00")),
                e -> assertThat(e.evaluar(GRUPO).hayAlerta()).isFalse());
        conMayor(() -> Optional.of(bob("0.00")), e -> {
            var r = e.evaluar(GRUPO);
            assertThat(r.hayAlerta()).isTrue();
            assertThat(r.faltante()).contains(bob("500.00"));
        });
    }

    @Test
    @DisplayName(
            "invalido: el mayor no responde → no verificable, nunca solvente; moneda distinta o saldo negativo → error")
    void invalido() {
        conMayor(Optional::empty, e -> {
            var r = e.evaluar(GRUPO);
            assertThat(r.estado()).isEqualTo(Estado.NO_VERIFICABLE);
            assertThat(r.hayAlerta()).isFalse();
        });
        conMayor(() -> Optional.of(Dinero.de("900.00", Moneda.USD)), e -> assertThatThrownBy(() -> e.evaluar(GRUPO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("monedas distintas"));
        conMayor(() -> Optional.of(bob("-1.00")), e -> assertThatThrownBy(() -> e.evaluar(GRUPO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("negativo"));
    }

    @Test
    @DisplayName("invalido: un umbral en PORCENTAJE no se adivina (DECISION_REQUIRED) y se rechaza")
    void umbralEnPorcentaje() {
        new ApplicationContextRunner()
                .withUserConfiguration(ParametrosDelModeloA.class, EvaluarSolvenciaDelFondo.class)
                .withBean(SaldoDelFondoEnElMayor.class, () -> (g, m) -> Optional.of(bob("1000.00")))
                .withPropertyValues(
                        "aportaya.modelo-a.habilitado=true",
                        "aportaya.modelo-a.parametros.umbral-de-solvencia.unidad=PORCENTAJE")
                .withInitializer(c -> {
                    c.getEnvironment().setActiveProfiles("modelo-a-sintetico");
                    ConfigDataEnvironmentPostProcessor.applyTo(c.getEnvironment());
                })
                .run(ctx -> assertThatThrownBy(() ->
                                ctx.getBean(EvaluarSolvenciaDelFondo.class).evaluar(GRUPO))
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("DECISION_REQUIRED"));
    }
}
