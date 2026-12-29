package bo.aportaya.conversaciones.aplicacion.soporte;

import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Lo que devuelven CU-160 y CU-161. La vista de la persona no tiene prioridad, responsable ni version (ADR-075 §4). */
public final class VistasDeSoporte {

    private VistasDeSoporte() {}

    public record Referencia(String tipo, UUID id) {}

    public record VistaTicket(
            UUID id,
            String codigo,
            String categoria,
            String asunto,
            String estado,
            Referencia referencia,
            long ultimaSecuencia,
            long noLeidos,
            OffsetDateTime abiertoEn,
            OffsetDateTime ultimoMovimientoEn,
            OffsetDateTime resueltoEn,
            OffsetDateTime cerradoEn,
            boolean repetido,
            VistaReclamo reclamo,
            VistaEncuesta encuesta,
            boolean sePuedeCalificar) {}

    /** Lo que contesto la persona; los dos lados ven lo mismo. */
    public record VistaEncuesta(int puntaje, String comentario, OffsetDateTime creadaEn) {}

    /** Un texto que el equipo reutiliza. {@code autor}: quien la cambio por ultima vez. */
    public record VistaRespuesta(
            UUID id,
            String titulo,
            String texto,
            String categoria,
            long version,
            VistaOperador autor,
            OffsetDateTime actualizadaEn) {}

    /** El reclamo de entrega (CU-162). Los dos lados ven lo mismo; quien resolvio no sale. */
    public record VistaReclamo(
            UUID id,
            UUID socioId,
            String motivo,
            String monto,
            String moneda,
            String estado,
            OffsetDateTime venceRespuestaEn,
            OffsetDateTime respondidoEn,
            String resolucion,
            OffsetDateTime terminadoEn) {}

    /** Como quedo una respuesta guardada tras un cambio. {@code activa} falsa: esa version la archivo. */
    public record VistaVersion(
            long version,
            String titulo,
            String texto,
            String categoria,
            boolean activa,
            VistaOperador autor,
            OffsetDateTime ocurridoEn) {}

    public record VistaOperador(UUID id, String alias, boolean soyYo) {}

    /** {@code comun}: lo mismo que ve la persona; el resto es solo del backoffice. */
    public record VistaEnAtencion(
            VistaTicket comun,
            UUID personaId,
            String prioridad,
            VistaOperador operador,
            long version,
            OffsetDateTime vencePrimeraRespuestaEn,
            OffsetDateTime primeraRespuestaEn,
            OffsetDateTime venceResolucionEn,
            OffsetDateTime proximoVencimientoEn,
            boolean vencido,
            boolean cuentaSuspendida,
            Boolean referenciaVerificada,
            VistaPropuesta propuesta) {

        /** Sin reclamo de entrega no hay propuesta. */
        public VistaEnAtencion(
                VistaTicket comun,
                UUID personaId,
                String prioridad,
                VistaOperador operador,
                long version,
                OffsetDateTime vencePrimeraRespuestaEn,
                OffsetDateTime primeraRespuestaEn,
                OffsetDateTime venceResolucionEn,
                OffsetDateTime proximoVencimientoEn,
                boolean vencido,
                boolean cuentaSuspendida,
                Boolean referenciaVerificada) {
            this(
                    comun,
                    personaId,
                    prioridad,
                    operador,
                    version,
                    vencePrimeraRespuestaEn,
                    primeraRespuestaEn,
                    venceResolucionEn,
                    proximoVencimientoEn,
                    vencido,
                    cuentaSuspendida,
                    referenciaVerificada,
                    null);
        }
    }

    /** La resolucion de un reclamo de entrega que espera a otra persona (CU-162). Solo la ve el backoffice. */
    public record VistaPropuesta(String resolucion, String motivo, boolean esMia, OffsetDateTime propuestaEn) {}

    public record VistaAdjunto(UUID id, String tipoDetectado, long bytes) {}

    public record VistaMensaje(
            UUID id,
            UUID ticketId,
            long secuencia,
            String lado,
            boolean esMio,
            UUID idCliente,
            String texto,
            VistaAdjunto adjunto,
            OffsetDateTime enviadoEn,
            boolean repetido) {}

    public record PaginaDeMensajes(List<VistaMensaje> elementos, boolean hayAnteriores, boolean hayPosteriores) {}

    public record VistaNota(UUID id, String texto, VistaOperador autor, OffsetDateTime creadaEn, boolean repetida) {}

    public record VistaEvento(
            long version,
            String tipo,
            VistaOperador actor,
            boolean porLaPersona,
            String de,
            String a,
            String motivo,
            OffsetDateTime ocurridoEn) {}

    public record Pagina<T>(List<T> elementos, String proximoCursor) {}

    /** Los bytes de una foto; el tipo es el que se detecto al subirla, no el que diga el almacen. */
    public record FotoDelTicket(InputStream datos, long bytes, String tipo) {}

    public record Atencion(
            List<java.time.DayOfWeek> dias,
            java.time.LocalTime desde,
            java.time.LocalTime hasta,
            String zona,
            boolean abiertoAhora,
            int primeraRespuestaMinutos) {}
}
