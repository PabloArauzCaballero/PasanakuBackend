package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.common.KafkaException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

/** N1 · los oyentes esperan al broker, y un arranque que falla se reintenta. */
class ConectorDeOyentesTest {

    private final MessageListenerContainer oyente = mock(MessageListenerContainer.class);
    private final KafkaListenerEndpointRegistry registro = mock(KafkaListenerEndpointRegistry.class);
    private final ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    private final AtomicBoolean hayBroker = new AtomicBoolean();
    private final BrokerDisponible broker = new BrokerDisponible() {
        @Override
        public boolean disponible() {
            return hayBroker.get();
        }

        @Override
        public boolean comprobar() {
            return hayBroker.get();
        }
    };

    @SuppressWarnings("unchecked")
    private ConectorDeOyentes conector() {
        ObjectProvider<KafkaListenerEndpointRegistry> proveedor = mock(ObjectProvider.class);
        when(proveedor.getIfAvailable()).thenReturn(registro);
        when(registro.getListenerContainers()).thenReturn(List.of(oyente));
        return new ConectorDeOyentes(proveedor, broker, eventos);
    }

    @Test
    @DisplayName("con broker arranca en el mismo hilo y no avisa de una conexion tardia")
    void conBroker() {
        hayBroker.set(true);
        ConectorDeOyentes conector = conector();
        conector.start();
        conector.start();
        verify(oyente).start();
        verify(eventos, never()).publishEvent(new BrokerConectado());
        assertThat(conector.isRunning()).isTrue();
        conector.stop();
        assertThat(conector.isRunning()).isFalse();
    }

    @Test
    @DisplayName("sin broker no arranca nada; cuando aparece, arranca y avisa")
    void sinBroker() {
        ConectorDeOyentes conector = conector();
        conector.start();
        verify(oyente, never()).start();
        hayBroker.set(true);
        verify(oyente, timeout(4000)).start();
        verify(eventos, timeout(4000)).publishEvent(new BrokerConectado());
        conector.stop();
    }

    @Test
    @DisplayName("si el oyente no arranca, el servicio sigue y se vuelve a intentar")
    void reintentaElQueFalla() {
        hayBroker.set(true);
        doThrow(new KafkaException("sin nombre")).doNothing().when(oyente).start();
        ConectorDeOyentes conector = conector();
        conector.start();
        verify(oyente, timeout(4000).times(2)).start();
        conector.stop();
    }
}
