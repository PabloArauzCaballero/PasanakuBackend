package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.CoberturaDeLasVencidas;
import bo.aportaya.garantia.aplicacion.CrearFondoDelGrupo;
import bo.aportaya.garantia.consumo.ConsumidorDeCicloDelGrupoKafka;
import bo.aportaya.garantia.trabajos.TrabajosDelModeloA;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Con el interruptor apagado las piezas nuevas NO existen: nadie lee los temas de grupos, no corre ninguna tarea, no se
 * escribe ningun asiento ni se llama al mayor. Se arman sin ninguna dependencia: si una sola existiera, el contexto
 * fallaria.
 */
class ModeloAApagadoTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(
                    CierreDelFondoDelModeloA.class,
                    CoberturaDeLasVencidas.class,
                    CrearFondoDelGrupo.class,
                    ConsumidorDeCicloDelGrupoKafka.class,
                    TrabajosDelModeloA.class,
                    SaldoDelFondoPorHttp.class,
                    GuardiaDelModeloA.class);

    @Test
    @DisplayName("apagado, o sin la variable, no nace ninguna pieza del modelo A")
    void apagado() {
        contexto.run(c -> {
            assertThat(c).hasNotFailed();
            assertThat(c.getBeansOfType(CierreDelFondoDelModeloA.class)).isEmpty();
            assertThat(c.getBeansOfType(TrabajosDelModeloA.class)).isEmpty();
        });
        contexto.withPropertyValues("aportaya.modelo-a.habilitado=false").run(c -> {
            assertThat(c).hasNotFailed();
            for (Class<?> pieza : new Class<?>[] {
                CierreDelFondoDelModeloA.class,
                CoberturaDeLasVencidas.class,
                CrearFondoDelGrupo.class,
                ConsumidorDeCicloDelGrupoKafka.class,
                TrabajosDelModeloA.class,
                SaldoDelFondoPorHttp.class
            }) {
                assertThat(c.getBeansOfType(pieza)).isEmpty();
            }
        });
    }
}
