package bo.aportaya.notificaciones.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria.Resultado;
import bo.aportaya.notificaciones.dominio.Canal;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** E6 · La métrica de llamadas a proveedores: mide, clasifica y no lleva datos de nadie. */
class MedicionDeProveedoresTest {

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final MedicionDeProveedores medicion =
            new MedicionDeProveedores(metricas, new AdaptadoresConectados("simulado", false, "simulado", true));

    private long llamadas(String resultado) {
        return metricas.get(MedicionDeProveedores.METRICA)
                .tag("resultado", resultado)
                .timer()
                .count();
    }

    @Test
    @DisplayName(
            "Dada una llamada aceptada · Cuando se registra · Entonces suma su duración con su proveedor y adaptador")
    void aceptada() {
        medicion.registrar("SMS_LOCAL", Canal.SMS, new Resultado(true, "id-1", null), Duration.ofMillis(120));

        var serie = metricas.get(MedicionDeProveedores.METRICA)
                .tag("proveedor", "SMS_LOCAL")
                .timer();
        assertThat(serie.totalTime(TimeUnit.MILLISECONDS)).isEqualTo(120);
        assertThat(serie.getId().getTag("adaptador")).isEqualTo("SIMULADO");
    }

    @Test
    @DisplayName("rechaza etiquetas abiertas: un código de error cualquiera cae en RECHAZADO y no crea su propia serie")
    void clasifica() {
        medicion.preparar("SMS_LOCAL", List.of("SMS"));
        for (String codigo : new String[] {
            "TIEMPO_AGOTADO", "ERROR_DEL_ADAPTADOR", "PROVEEDOR_NO_DISPONIBLE", "+59170000000 no existe", null
        }) {
            medicion.registrar("SMS_LOCAL", Canal.SMS, new Resultado(false, null, codigo), Duration.ofMillis(5));
        }

        assertThat(llamadas("ACEPTADO")).isZero();
        assertThat(llamadas("TIEMPO_AGOTADO")).isEqualTo(1);
        assertThat(llamadas("ERROR")).isEqualTo(2);
        assertThat(llamadas("RECHAZADO")).isEqualTo(2);
        // El registro en memoria agrega un indicador por corte del histograma: se miran solo los temporizadores.
        var series = metricas.get(MedicionDeProveedores.METRICA).timers();
        assertThat(series).hasSize(4);
        Set<String> etiquetas = series.stream()
                .flatMap(m -> m.getId().getTags().stream())
                .map(Tag::getKey)
                .collect(Collectors.toSet());
        assertThat(etiquetas).containsExactlyInAnyOrder("proveedor", "canal", "adaptador", "resultado");
    }
}
