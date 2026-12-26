package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.trabajos.ControlDeSaldosContables;
import bo.aportaya.nucleofinanciero.trabajos.VencimientoDeRetenciones;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/** Condicion 250 · con mucho acumulado se puede desplegar apagado: {@code APORTAYA_RETENCION_VENCIMIENTO_CRON=-}. */
class CU13VencimientoApagadoTest extends BaseConRolReal {

    @Autowired
    private List<ScheduledTaskHolder> programados;

    private long programadosDe(Class<?> trabajo) {
        return programados.stream()
                .flatMap(h -> h.getScheduledTasks().stream())
                .filter(t -> t.toString().contains(trabajo.getName()))
                .count();
    }

    @Test
    @DisplayName("compensa · con un guion el servicio arranca y este trabajo no queda programado; los demas si")
    void apagado() {
        assertThat(programadosDe(VencimientoDeRetenciones.class)).isZero();
        assertThat(programadosDe(ControlDeSaldosContables.class)).isOne();
    }

    @Test
    @DisplayName("compensa · la variable del entorno es la que lo apaga; sin ella corre cada minuto")
    void laVariable() throws IOException {
        assertThat(cronCon(Map.of())).isEqualTo("40 * * * * *");
        assertThat(cronCon(Map.of("APORTAYA_RETENCION_VENCIMIENTO_CRON", "-"))).isEqualTo("-");
    }

    /** El application.yml que va en el jar, no el de las pruebas. */
    private static String cronCon(Map<String, Object> entorno) throws IOException {
        var ambiente = new StandardEnvironment();
        ambiente.getPropertySources().addFirst(new MapPropertySource("entorno", entorno));
        new YamlPropertySourceLoader()
                .load("jar", new ClassPathResource("application.yml"))
                .forEach(ambiente.getPropertySources()::addLast);
        return ambiente.getRequiredProperty("aportaya.retencion.vencimiento.cron");
    }
}
