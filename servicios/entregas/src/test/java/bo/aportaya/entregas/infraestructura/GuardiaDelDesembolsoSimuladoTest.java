package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * D35 · en produccion la entrega automatica y el ACH simulado NO arrancan: no existe un proveedor real. TEST corre con el
 * perfil {@code local}. Sin base ni red: solo si el contexto levanta o no.
 */
class GuardiaDelDesembolsoSimuladoTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withUserConfiguration(GuardiaDelDesembolsoSimulado.class);

    @Test
    @DisplayName("invalido: en produccion con la entrega automatica encendida el proceso no levanta")
    void produccionConLaSagaEncendida() {
        runner.withPropertyValues(
                        "spring.profiles.active=production", "aportaya.entrega-automatica.habilitada=true")
                .run(ctx -> assertThat(ctx.getStartupFailure())
                        .hasRootCauseInstanceOf(IllegalStateException.class)
                        .hasStackTraceContaining("no existe un proveedor"));
    }

    @Test
    @DisplayName("invalido: en produccion con el ACH simulado encendido el proceso no levanta")
    void produccionConElAchSimulado() {
        runner.withPropertyValues(
                        "spring.profiles.active=production",
                        "aportaya.proveedor-desembolso.ach-simulado.habilitado=true")
                .run(ctx -> assertThat(ctx.getStartupFailure()).isNotNull());
    }

    @Test
    @DisplayName("correcto: en produccion apagados (por omision) el proceso levanta")
    void produccionApagado() {
        runner.withPropertyValues("spring.profiles.active=production")
                .run(ctx -> assertThat(ctx).hasNotFailed());
        runner.withPropertyValues(
                        "spring.profiles.active=production",
                        "aportaya.entrega-automatica.habilitada=false",
                        "aportaya.proveedor-desembolso.ach-simulado.habilitado=false")
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }

    @Test
    @DisplayName("limite: en local y en test (TEST corre con local) la guardia no existe y se puede encender")
    void localYTestPuedenEncender() {
        for (String perfil : new String[] {"local", "test"}) {
            runner.withPropertyValues(
                            "spring.profiles.active=" + perfil,
                            "aportaya.entrega-automatica.habilitada=true",
                            "aportaya.proveedor-desembolso.ach-simulado.habilitado=true")
                    .run(ctx -> assertThat(ctx).hasNotFailed());
        }
    }
}
