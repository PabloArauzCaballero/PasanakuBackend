package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AprobacionDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.PagoRepositorio.Pago;
import bo.aportaya.aportes.infraestructura.PagoRepositorio.Reembolso;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * CU-19 · que pasa cuando se aprueba un reembolso, segun por donde entro la plata.
 *
 * <ul>
 *   <li><b>Cuota pagada con saldo</b>: {@code nucleo-financiero} la devuelve sola a la billetera. Queda {@code EJECUTADO}, la
 *       cuota vuelve a deberse y sale el aviso para el libro.
 *   <li><b>Cuota pagada por QR o por otro medio</b>: nadie la devuelve solo. Queda {@code APROBADO}, que es «falta devolver», y no
 *       se dice que se hizo. La plata sigue en el grupo, asi que la cuota sigue pagada: reabrirla le cobraria a la persona algo que
 *       todavia no recupero. Se ve en {@code listarReembolsosPorDevolver}, y avisa la alarma.
 * </ul>
 */
final class EfectoDeAprobarUnReembolso {

    static final String EJECUTADO = "EJECUTADO";
    static final String APROBADO = "APROBADO";

    private static final String CON_SALDO = "BILLETERA_MOVIL";

    private final AprobacionDeReembolsoRepositorio aprobaciones;
    private final DevolucionDeUnPago devolucion;
    private final AuditoriaRepositorio auditoria;
    private final Outbox outbox;

    EfectoDeAprobarUnReembolso(
            AprobacionDeReembolsoRepositorio aprobaciones,
            DevolucionDeUnPago devolucion,
            AuditoriaRepositorio auditoria,
            Outbox outbox) {
        this.aprobaciones = aprobaciones;
        this.devolucion = devolucion;
        this.auditoria = auditoria;
        this.outbox = outbox;
    }

    String estadoAlAprobar(DSLContext dsl, UUID pagoId) {
        return CON_SALDO.equals(aprobaciones.canalDelPago(dsl, pagoId)) ? EJECUTADO : APROBADO;
    }

    /** @return el estado con que queda la cuota. */
    String aplicar(
            DSLContext dsl,
            String estado,
            Reembolso reembolso,
            Pago pago,
            Obligacion obligacion,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        UUID correlacion = UUID.fromString(ctx.traza().id());

        // H5/H7.S6 (PR4-seguridad): operacion critica — rastro append-only con quien aprobo, sobre que reembolso y
        // el estado nuevo. Sin montos de terceros ni tokens: solo lo que un auditor necesita.
        auditoria.registrar(
                dsl,
                "reembolso",
                reembolso.id(),
                "APROBACION",
                ctx.usuarioId(),
                ctx.rol(),
                correlacion,
                null,
                "{\"estado\":\"%s\",\"obligacionId\":\"%s\"}".formatted(estado, obligacion.id()),
                null,
                ahora);
        if (!EJECUTADO.equals(estado)) {
            return obligacion.estado();
        }

        // La obligacion vuelve a estar pendiente por ese importe: si quedara dada
        // por pagada, el faltante lo absorben los demas del grupo sin enterarse.
        // R19-07 · vencida la gracia, queda EN_MORA por el unico punto que avisa (una vez por cuota).
        String estadoNuevo = devolucion.quitar(
                dsl, obligacion, reembolso.monto(), MoraDeCuotasVencidas.POR_REEMBOLSO, correlacion);
        // El movimiento de dinero lo hace nucleo-financiero (invariante 12).
        outbox.emitir(
                dsl,
                AvisoDeReembolsoEjecutado.de(dsl, reembolso.id(), pago, obligacion, reembolso.monto(), correlacion));
        return estadoNuevo;
    }
}
