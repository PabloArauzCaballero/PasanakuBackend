package bo.aportaya.notificaciones.consumo;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/** A quien se dirige el aviso de un ticket vencido. Sin base: la fila y su repeticion las prueba AvisosDeSoporteResilienciaTest. */
class ConsumidorDeSoporteTest {

    private static final UUID TICKET = UUID.fromString("0c000000-0000-4000-8000-000000000306");
    private static final UUID OPERADOR = UUID.fromString("0c000000-0000-4000-8000-0000000000a6");
    private static final String CLAVE = "vencido:" + TICKET + ":2026-12-25T13:00Z";

    private final AvisoInternoRepositorio internos = mock(AvisoInternoRepositorio.class);
    /** La marca de «ya procesado» siempre dice que es la primera vez. */
    private final ConsumidorDeSoporteKafka soporte = new ConsumidorDeSoporteKafka(
            new Datos(
                    DSL.using(new MockConnection(pedido -> new MockResult[] {new MockResult(1)}), SQLDialect.POSTGRES)),
            mock(NotificacionRepositorio.class),
            mock(CU80DespacharNotificacion.class),
            internos,
            Reloj.delSistema(),
            new SinBase());

    @Test
    @DisplayName("correcto: el vencido sin tomar va al permiso TICKET_ATENDER, no a una persona ni a un rol")
    void sinTomarVaAlPermiso() {
        soporte.alVencer(vencimiento(""));

        verificarAviso(null, "TICKET_ATENDER", "nadie lo tomó");
    }

    @Test
    @DisplayName("correcto: el que ya tiene operador va solo a esa persona")
    void tomadoVaALaPersona() {
        soporte.alVencer(vencimiento(OPERADOR.toString()));

        verificarAviso(OPERADOR, null, "a tu nombre");
    }

    @Test
    @DisplayName(
            "invalido: un operador que no es un identificador se rechaza; no se avisa a todo el equipo en su lugar")
    void operadorIlegible() {
        assertThatThrownBy(() -> soporte.alVencer(vencimiento("no-es-uuid")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(internos);
    }

    private void verificarAviso(UUID usuario, String codigo, String texto) {
        verify(internos)
                .crearUnaVez(
                        any(),
                        eq(CLAVE),
                        usuario == null ? isNull() : eq(usuario),
                        codigo == null ? isNull() : eq(codigo),
                        eq("Ticket de soporte vencido"),
                        contains(texto),
                        eq("ALERTA"),
                        eq("/soporte/tickets/" + TICKET),
                        any());
        verifyNoMoreInteractions(internos);
    }

    private static ConsumerRecord<String, String> vencimiento(String operador) {
        var registro = new ConsumerRecord<String, String>(
                "aportaya.conversaciones.ticket_vencido",
                0,
                0,
                "k",
                "{\"ticketId\":\"%s\",\"codigo\":\"SOP-ABCD2345\",\"operadorId\":\"%s\",\"vencioEn\":\"2026-12-25T13:00Z\"}"
                        .formatted(TICKET, operador));
        registro.headers()
                .add(new RecordHeader("type", "conversaciones.ticket_vencido".getBytes(StandardCharsets.UTF_8)))
                .add(new RecordHeader("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8)));
        return registro;
    }

    /** Abre y cierra la transaccion que exige {@code Datos}, sin una base detras. */
    private static final class SinBase extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaccion, TransactionDefinition definicion) {}

        @Override
        protected void doCommit(DefaultTransactionStatus estado) {}

        @Override
        protected void doRollback(DefaultTransactionStatus estado) {}
    }
}
