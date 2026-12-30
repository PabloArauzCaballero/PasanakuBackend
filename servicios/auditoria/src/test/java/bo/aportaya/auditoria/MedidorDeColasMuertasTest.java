package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.auditoria.trabajos.MedidorDeColasMuertas;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas.MensajeMuerto;
import bo.aportaya.plataforma.mensajeria.LectorDeColasMuertas.Situacion;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class MedidorDeColasMuertasTest {

    private final LectorDeColasMuertas lector = mock(LectorDeColasMuertas.class);
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    @Test
    @DisplayName("la medida sube con lo pendiente, se conserva si no se puede leer y baja al atenderse")
    @SuppressWarnings("unchecked")
    void medida() {
        ObjectProvider<LectorDeColasMuertas> proveedor = mock(ObjectProvider.class);
        when(proveedor.getIfAvailable()).thenReturn(lector);
        var medidor = new MedidorDeColasMuertas(proveedor, metricas);

        leido(false, muerto(0), muerto(1));
        medidor.medir();
        assertThat(pendientes()).isEqualTo(2);

        when(lector.listar()).thenThrow(new IllegalStateException("broker caido"));
        when(lector.bandeja()).thenThrow(new IllegalStateException("broker caido"));
        medidor.medir();
        assertThat(pendientes()).isEqualTo(2);

        leido(false);
        medidor.medir();
        assertThat(metricas.find("aportaya.kafka.cola_muerta.pendientes").gauges())
                .isEmpty();
    }

    @Test
    @DisplayName("una lectura recortada no baja la medida: lo que no se miro puede seguir pendiente")
    @SuppressWarnings("unchecked")
    void recortada() {
        ObjectProvider<LectorDeColasMuertas> proveedor = mock(ObjectProvider.class);
        when(proveedor.getIfAvailable()).thenReturn(lector);
        var medidor = new MedidorDeColasMuertas(proveedor, metricas);
        leido(false, muerto(0), muerto(1));
        medidor.medir();

        leido(true);
        medidor.medir();
        assertThat(pendientes()).isEqualTo(2);

        leido(true, muerto(0), muerto(1), muerto(2));
        medidor.medir();
        assertThat(pendientes()).isEqualTo(3);

        leido(false, muerto(2));
        medidor.medir();
        assertThat(pendientes()).isEqualTo(1);
    }

    private void leido(boolean recortada, MensajeMuerto... mensajes) {
        org.mockito.Mockito.doReturn(List.of(mensajes)).when(lector).listar();
        org.mockito.Mockito.doReturn(new LectorDeColasMuertas.Lectura(List.of(mensajes), recortada, 100))
                .when(lector)
                .bandeja();
    }

    private double pendientes() {
        System.gc();
        return metricas.get("aportaya.kafka.cola_muerta.pendientes")
                .tag("topico", "aportaya.x")
                .gauge()
                .value();
    }

    private static MensajeMuerto muerto(long posicion) {
        return new MensajeMuerto("aportaya.x", 0, posicion, null, null, Instant.EPOCH, 0, Situacion.PENDIENTE);
    }
}
