package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

/** R12-02 · el proceso de una vez reprocesa el topico pedido y nada mas. (El reproceso real: ReprocesoDeColaMuertaKafkaTest.) */
class ReprocesoPorArranqueTest {

    @Test
    @DisplayName("R12-02: con aportaya.kafka.reproceso.topico, la corrida reprocesa ESE topico con su tope de tiempo")
    void reprocesaElTopicoPedido() throws Exception {
        var reproceso = mock(ReprocesoDeColaMuerta.class);
        when(reproceso.reprocesar(any(), any())).thenReturn(new ReprocesoDeColaMuerta.Resultado(2, 1));

        new ReprocesoPorArranque(reproceso, "aportaya.aportes.aporte_cobrado", Duration.ofMinutes(2), false, null)
                .run(new DefaultApplicationArguments());

        verify(reproceso).reprocesar(eq("aportaya.aportes.aporte_cobrado"), eq(Duration.ofMinutes(2)));
    }

    @Test
    @DisplayName("R12-02: un topico que no es de la casa (o con caracteres raros) no se reprocesa")
    void rechazaUnTopicoAjeno() {
        var reproceso = mock(ReprocesoDeColaMuerta.class);

        var corrida = new ReprocesoPorArranque(reproceso, "otro.topico\n", Duration.ofMinutes(2), false, null);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> corrida.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(org.mockito.Mockito.mockingDetails(reproceso).getInvocations())
                .isEmpty();
    }

    @Test
    @DisplayName("el tema de los atrasados tambien se reprocesa; con otro final, no")
    void aceptaLosAtrasados() throws Exception {
        var reproceso = mock(ReprocesoDeColaMuerta.class);
        when(reproceso.reprocesar(any(), any())).thenReturn(new ReprocesoDeColaMuerta.Resultado(1, 0));
        String tema = "aportaya.garantia.fondo_devuelto" + ReenvioDeAtrasados.SUFIJO;

        new ReprocesoPorArranque(reproceso, tema, Duration.ofMinutes(2), false, null)
                .run(new DefaultApplicationArguments());

        verify(reproceso).reprocesar(eq(tema), any());
        var otro = new ReprocesoPorArranque(reproceso, tema + ".DLT", Duration.ofMinutes(2), false, null);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> otro.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
