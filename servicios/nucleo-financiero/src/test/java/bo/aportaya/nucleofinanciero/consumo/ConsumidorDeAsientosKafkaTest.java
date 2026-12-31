package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El borde con Kafka, sin broker: lo que se lee del sobre que arma {@code Relevo} ({@code event_id}, {@code type},
 * {@code correlation_id} en cabeceras, payload JSON en el cuerpo). No cubre el broker real ni el contenedor de listeners.
 */
class ConsumidorDeAsientosKafkaTest {

    private static ConsumerRecord<String, String> registro(String cuerpo, String... cabeceras) {
        var r = new ConsumerRecord<>("aportaya.entregas.desembolso_acreditado", 0, 0L, "clave", cuerpo);
        for (int i = 0; i < cabeceras.length; i += 2) {
            r.headers().add(cabeceras[i], cabeceras[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return r;
    }

    @Test
    @DisplayName("correcto: lee el id del evento, su tipo, la correlacion y el payload")
    void correcto() {
        UUID evento = UUID.randomUUID();
        UUID correlacion = UUID.randomUUID();
        var e = ConsumidorDeAsientosKafka.leer(registro(
                "{\"asiento\":{\"origenTipo\":\"AJUSTE\"}}",
                "event_id",
                evento.toString(),
                "type",
                "entregas.desembolso_acreditado",
                "correlation_id",
                correlacion.toString()));
        assertThat(e.eventoId()).isEqualTo(evento);
        assertThat(e.tipo()).isEqualTo("entregas.desembolso_acreditado");
        assertThat(e.correlationId()).isEqualTo(correlacion);
        assertThat(e.carga().path("asiento").path("origenTipo").asText()).isEqualTo("AJUSTE");
    }

    @Test
    @DisplayName("invalido: falta una cabecera, el id no es UUID o el cuerpo no es JSON se RECHAZA, nunca se ignora")
    void invalido() {
        String id = UUID.randomUUID().toString();
        assertThatThrownBy(() -> ConsumidorDeAsientosKafka.leer(registro("{}", "type", "t", "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAsientosKafka.leer(
                        registro("{}", "event_id", "no-es-uuid", "type", "t", "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAsientosKafka.leer(
                        registro("esto no es json", "event_id", id, "type", "t", "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ConsumidorDeAsientosKafka.leer(
                        registro(null, "event_id", id, "type", "t", "correlation_id", id)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "compensa: la devolucion del banco va a quien mueve la billetera, no al consumo que solo asienta; el resto, como antes")
    void aQuienLeToca() {
        var soloAsiento = mock(ConsumoDeAsientos.class);
        var conBilletera = mock(AsentarConBilletera.class);
        var devueltas = mock(ReversarConBilletera.class);
        var hecho = new AsentarConBilletera.Salida(
                AsentarConBilletera.Resultado.APLICADA, Optional.empty(), Optional.empty());
        when(devueltas.procesar(any())).thenReturn(hecho);
        when(conBilletera.procesar(any())).thenReturn(hecho);
        when(soloAsiento.procesar(any()))
                .thenReturn(new ConsumoDeAsientos.Salida(ConsumoDeAsientos.Resultado.REGISTRADO, Optional.empty()));
        var consumidor = new ConsumidorDeAsientosKafka(soloAsiento, conBilletera, devueltas, null);

        consumidor.alDevolver(deTipo("entregas.entrega_reversada"));
        verify(devueltas).procesar(any());
        verifyNoInteractions(conBilletera, soloAsiento);
        consumidor.alRecibir(deTipo("entregas.desembolso_acreditado"));
        verify(conBilletera).procesar(any());
        consumidor.alRecibir(deTipo("garantia.recargo_anulado"));
        verify(soloAsiento).procesar(any());
        verifyNoMoreInteractions(devueltas, conBilletera, soloAsiento);
    }

    private static ConsumerRecord<String, String> deTipo(String tipo) {
        String id = UUID.randomUUID().toString();
        return registro("{}", "event_id", id, "type", tipo, "correlation_id", id);
    }

    @Test
    @DisplayName(
            "F2.L1.M01 · el consumidor no escucha respaldo ni cobertura empresarial: solo el desembolso confirmado, la comision devengada y los movimientos del fondo del grupo (D24)")
    void sinTopicosDeRespaldo() throws Exception {
        var escucha = ConsumidorDeAsientosKafka.class
                .getMethod("alRecibir", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        // H1.S2.M1: la comision devengada se suma a la lista; D24: tambien los movimientos del FONDO del
        // grupo (plata de los participantes: devolucion, cobertura, abono, recargo y cierre). Lo prohibido sigue sin
        // estar.
        // Y los mismos, reenviados: AtrasadosContratoTest mira que cada uno tenga su tema propio.
        var entrega = ConsumidorDeAsientosKafka.class
                .getMethod("alEntregar", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        assertThat(entrega.topics())
                .containsExactlyInAnyOrder(
                        "aportaya.entregas.desembolso_acreditado", "aportaya.entregas.desembolso_acreditado.atrasados");
        assertThat(entrega.groupId()).as("sigue desde lo ya leido").isEqualTo(escucha.groupId());
        assertThat(escucha.topics())
                .filteredOn(tema -> !tema.endsWith(".atrasados"))
                .containsExactlyInAnyOrder(
                        "aportaya.tarifas.comision_devengada",
                        "aportaya.garantia.fondo_devuelto",
                        "aportaya.garantia.cobertura_aplicada",
                        "aportaya.garantia.deuda_abonada",
                        "aportaya.garantia.cobertura_reintegrada",
                        "aportaya.garantia.partida_devuelta",
                        "aportaya.garantia.recargo_aplicado",
                        "aportaya.garantia.recargo_anulado",
                        "aportaya.garantia.fondo_cerrado",
                        "aportaya.aportes.pago_por_aplicar_registrado");
        assertThat(String.join(",", escucha.topics())).doesNotContain("respaldo_", "cobertura_empresarial");
    }

    @Test
    @DisplayName(
            "fuera de orden: deshacer un pago por aplicar se escucha en otro grupo que registrarlo: si se adelanta, no impide leer lo que espera")
    void resolverUnPagoPorAplicarTieneSuPropioOyente() throws Exception {
        var resolver = ConsumidorDeAsientosKafka.class
                .getMethod("alResolverUnPagoPorAplicar", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        var asientos = ConsumidorDeAsientosKafka.class
                .getMethod("alRecibir", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        assertThat(resolver.topics())
                .containsExactlyInAnyOrder(
                        "aportaya.aportes.pago_por_aplicar_reversada",
                        "aportaya.aportes.pago_por_aplicar_reversada.atrasados");
        assertThat(resolver.groupId()).isNotEqualTo(asientos.groupId());
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolucion se escucha en otro grupo, para que un pago nuevo que se reintenta no impida leerla")
    void laDevolucionTieneSuPropioOyente() throws Exception {
        var devolucion = ConsumidorDeAsientosKafka.class
                .getMethod("alDevolver", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        var asientos = ConsumidorDeAsientosKafka.class
                .getMethod("alRecibir", ConsumerRecord.class)
                .getAnnotation(org.springframework.kafka.annotation.KafkaListener.class);
        assertThat(devolucion.topics())
                .containsExactlyInAnyOrder(
                        "aportaya.entregas.entrega_reversada", "aportaya.entregas.entrega_reversada.atrasados");
        assertThat(devolucion.groupId()).isNotEqualTo(asientos.groupId());
    }
}
