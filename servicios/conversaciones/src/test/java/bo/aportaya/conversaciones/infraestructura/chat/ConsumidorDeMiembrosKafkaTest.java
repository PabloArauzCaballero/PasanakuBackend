package bo.aportaya.conversaciones.infraestructura.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import bo.aportaya.plataforma.dominio.Reloj;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 · que pasa con el acceso cuando el aviso se entiende y no se puede aplicar. */
class ConsumidorDeMiembrosKafkaTest {

    private static final UUID SOCIO = UUID.randomUUID();
    private static final UUID USUARIO = UUID.randomUUID();

    private final MiembrosDelSocioPorReplica replica = mock(MiembrosDelSocioPorReplica.class);
    private final ConsumidorDeMiembrosKafka consumidor = new ConsumidorDeMiembrosKafka(replica, Reloj.delSistema());

    @Test
    @DisplayName("rechaza dejar el acceso ante un rol que no se conoce: se marca y el aviso va como ilegible")
    void rolDesconocido() {
        var falla = catchThrowable(() -> consumidor.procesar(aviso("OTRO", false)));

        assertThat(falla).isInstanceOf(IllegalArgumentException.class);
        verify(replica).sinVerificar(SOCIO, USUARIO, 4);
    }

    @Test
    @DisplayName("rechaza marcar con la base caida: el aviso se reintenta tal cual")
    void baseCaida() {
        var caida = new IllegalStateException(new SQLTransientConnectionException("sintetico"));
        alAplicar(caida);

        assertThat(catchThrowable(() -> consumidor.procesar(aviso("ATENCION", false))))
                .isSameAs(caida);
        verify(replica, never()).sinVerificar(any(), any(), anyLong());
    }

    @Test
    @DisplayName(
            "reintento sin tope de la baja que ni se aplica ni se marca, solo en su tema; el alta sigue con el comun")
    void niSeMarca() {
        var falla = new IllegalStateException(new SQLException("sintetico", "42501"));
        alAplicar(falla);
        doThrow(falla).when(replica).sinVerificar(SOCIO, USUARIO, 4);

        var baja = (Exception) catchThrowable(() -> consumidor.procesar(aviso("ATENCION", false)));
        var alta = (Exception) catchThrowable(() -> consumidor.procesar(aviso("ATENCION", true)));

        assertThat(espera(ConsumidorDeMiembrosKafka.TEMA, new IllegalStateException(baja)))
                .isTrue();
        assertThat(espera("aportaya.otro.tema", baja)).isFalse();
        assertThat(alta).isSameAs(falla);
    }

    private void alAplicar(RuntimeException falla) {
        doThrow(falla).when(replica).aplicar(any(), any(), any(), anyBoolean(), anyLong(), any());
    }

    private static boolean espera(String tema, Exception falla) {
        return ReintentoDeMiembros.espera(new ConsumerRecord<>(tema, 0, 0, "k", "v"), falla, 7) != null;
    }

    private static String aviso(String rol, boolean activo) {
        return "{\"socioId\":\"%s\",\"usuarioId\":\"%s\",\"rol\":\"%s\",\"activo\":%s,\"version\":4}"
                .formatted(SOCIO, USUARIO, rol, activo);
    }
}
