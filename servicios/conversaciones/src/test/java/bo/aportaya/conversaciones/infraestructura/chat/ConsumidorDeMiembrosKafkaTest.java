package bo.aportaya.conversaciones.infraestructura.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-145 · que pasa con el acceso cuando el aviso se entiende y no se puede aplicar. */
class ConsumidorDeMiembrosKafkaTest {

    private static final UUID SOCIO = UUID.randomUUID();
    private static final UUID USUARIO = UUID.randomUUID();

    private final MiembrosDelSocioPorReplica replica = mock(MiembrosDelSocioPorReplica.class);
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private final ConsumidorDeMiembrosKafka consumidor =
            new ConsumidorDeMiembrosKafka(replica, Reloj.delSistema(), metricas);

    @Test
    @DisplayName("rechaza dejar el acceso ante un rol que no se conoce: se marca y el aviso va como ilegible")
    void rolDesconocido() {
        var falla = catchThrowable(() -> consumidor.procesar(aviso("OTRO", false)));

        assertThat(falla).isInstanceOf(IllegalArgumentException.class);
        verify(replica).sinVerificar(eq(SOCIO), eq(USUARIO), eq(4L), any());
    }

    @Test
    @DisplayName("rechaza marcar con la base caida: el aviso se reintenta tal cual")
    void baseCaida() {
        var caida = new IllegalStateException(new SQLTransientConnectionException("sintetico"));
        alAplicar(caida);

        assertThat(catchThrowable(() -> consumidor.procesar(aviso("ATENCION", false))))
                .isSameAs(caida);
        verify(replica, never()).sinVerificar(any(), any(), anyLong(), any());
    }

    @Test
    @DisplayName("reintento sin tope de lo que ni se aplica ni se marca, sea baja o no, solo en su tema, y se cuenta")
    void niSeMarca() {
        var falla = new IllegalStateException(new SQLException("sintetico", "42501"));
        alAplicar(falla);
        doThrow(falla).when(replica).sinVerificar(eq(SOCIO), eq(USUARIO), eq(4L), any());
        assertThat(sinMarcar()).isZero();

        for (var aviso : new String[] {aviso("ATENCION", false), aviso("VENTAS", true), aviso("OTRO", true)}) {
            var sale = (Exception) catchThrowable(() -> consumidor.procesar(aviso));
            // Sin causa: con ella, quien clasifica por causas lo mandaria a la cola muerta sin reintentar.
            assertThat(sale).hasNoCause();
            assertThat(espera(ConsumidorDeMiembrosKafka.TEMA, new IllegalStateException(sale)))
                    .isTrue();
            assertThat(espera("aportaya.otro.tema", sale)).isFalse();
        }
        assertThat(sinMarcar()).isEqualTo(3);
    }

    @Test
    @DisplayName("rechaza insistir por una persona que no existe: no tiene acceso que negar")
    void personaQueNoExiste() {
        var falla = new IllegalStateException(new SQLException("sintetico", "23503"));
        alAplicar(falla);
        doThrow(falla).when(replica).sinVerificar(eq(SOCIO), eq(USUARIO), eq(4L), any());

        assertThat(catchThrowable(() -> consumidor.procesar(aviso("ATENCION", true))))
                .isSameAs(falla);
        assertThat(sinMarcar()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "9223372036854775808", "1.5", "true"})
    @DisplayName("rechaza una version fuera de rango como ilegible, sin tocar la replica")
    void versionInvalida(String version) {
        var cuerpo = aviso("ATENCION", false).replace("\"version\":4", "\"version\":" + version);

        assertThat(catchThrowable(() -> consumidor.procesar(cuerpo))).isInstanceOf(IllegalArgumentException.class);
        verify(replica, never()).aplicar(any(), any(), any(), anyBoolean(), anyLong(), any());
    }

    private double sinMarcar() {
        return metricas.get("aportaya.chat.accesos.sin.marcar").counter().count();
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
