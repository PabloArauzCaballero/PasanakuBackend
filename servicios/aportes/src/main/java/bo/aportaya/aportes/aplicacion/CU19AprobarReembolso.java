package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.PagoReembolsable;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CanalDelPagoRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReversaDePagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-19 · la segunda firma de un reembolso, y su ejecucion. La pone una persona distinta de quien lo pidio (R-SEG-04), de quien
 * pago la cuota y de su titular (R-BIL-57).
 */
@Service
public class CU19AprobarReembolso {

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final InteresEnElReembolso interes;
    private final CanalesDeReembolso canales;
    private final Outbox outbox;
    private final AuditoriaRepositorio auditoria;
    private final DevolucionDeUnPago devolucion;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public CU19AprobarReembolso(
            Datos datos,
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            InteresEnElReembolso interes,
            CanalesDeReembolso canales,
            Outbox outbox,
            AuditoriaRepositorio auditoria,
            DevolucionDeUnPago devolucion,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.interes = interes;
        this.canales = canales;
        this.outbox = outbox;
        this.auditoria = auditoria;
        this.devolucion = devolucion;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** Aprobar: queda en camino hasta que el libro confirme ({@link CU19SeguirElCierre#aplicado}). Quien aprueba no puede ser quien solicito ni quien pago. */
    public SalidaEjecucion aprobar(UUID reembolsoId, ContextoSesion ctx) {
        // R-BIL-57: la pregunta a grupos va antes, y el control adentro, con lo que contesto.
        var titular = interes.titularDeLaCuota(reembolsoId, ctx);
        return transaccion.execute(t -> ejecutar(reembolsoId, titular, ctx));
    }

    private SalidaEjecucion ejecutar(UUID reembolsoId, Optional<UUID> titular, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID correlacion = UUID.fromString(ctx.traza().id());

        return datos.conContexto(ctx, dsl -> {
            var reembolso = pagos.verReembolso(dsl, reembolsoId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso no existe."));

            // AP-CU19-04 · R-SEG-04.
            if (reembolso.solicitadoPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(19, 4), "Quien aprueba un reembolso no puede ser quien lo solicito.");
            }
            interes.exigirQueNoTengaParte(dsl, reembolso.pagoId(), titular, ctx.usuarioId());
            // El reintento de uno ya aprobado contesta lo de siempre.
            if (!"APROBADO".equals(reembolso.estado()) && !"EJECUTADO".equals(reembolso.estado())) {
                canales.exigir(CanalDelPagoRepositorio.de(dsl, reembolso.pagoId()));
            }
            // R8-23 · candado de la obligacion ANTES de ejecutar; la ejecucion exige el pago vigente en su escritura.
            var pago = pagos.ver(dsl, reembolso.pagoId()).orElseThrow();
            var obligacion = obligaciones.bloquear(dsl, pago.obligacionId()).orElseThrow();
            if (!pagos.ejecutarReembolso(dsl, reembolsoId, ctx.usuarioId(), ahora)) {
                // F1.L1.M09 · el reintento de quien ya lo aprobo recibe la misma respuesta, sin volver a mover nada.
                if (CierreDeAportesRepositorio.sigueAprobadoPor(dsl, reembolsoId, ctx.usuarioId())) {
                    // Se vuelve a leer: el que iba delante pudo cambiarlo mientras se esperaba el candado.
                    return new SalidaEjecucion(
                            reembolsoId,
                            pagos.verReembolso(dsl, reembolsoId).orElseThrow().estado(),
                            obligacion.id(),
                            obligacion.estado());
                }
                PagoReembolsable.exigir(
                        pagos.ver(dsl, reembolso.pagoId()).orElseThrow().estado());
                CU19ReembolsarPago.exigirSinCerrar(dsl, reembolso.pagoId());
                if (ReversaDePagoRepositorio.conReversaNoAplicada(dsl, reembolso.pagoId())) {
                    throw PagoReembolsable.devueltoEnLaBilletera(); // R8-27
                }
                throw new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso ya no esta solicitado.");
            }

            // La obligacion vuelve a estar pendiente por ese importe: si quedara dada
            // por pagada, el faltante lo absorben los demas del grupo sin enterarse.
            // R19-07 · vencida la gracia, queda EN_MORA por el unico punto que avisa (una vez por cuota).
            String estadoNuevo = devolucion.quitar(
                    dsl, obligacion, reembolso.monto(), MoraDeCuotasVencidas.POR_REEMBOLSO, correlacion);

            // H5/H7.S6 (PR4-seguridad): operacion critica — rastro append-only con quien aprobo, sobre que reembolso y
            // el estado nuevo. Sin montos de terceros ni tokens: solo lo que un auditor necesita.
            auditoria.registrar(
                    dsl,
                    "reembolso",
                    reembolsoId,
                    "APROBACION",
                    ctx.usuarioId(),
                    ctx.rol(),
                    correlacion,
                    null,
                    "{\"estado\":\"APROBADO\",\"obligacionId\":\"%s\"}".formatted(obligacion.id()),
                    null,
                    ahora);

            // El movimiento de dinero lo hace nucleo-financiero (invariante 12).
            outbox.emitir(
                    dsl,
                    AvisoDeReembolsoEjecutado.de(dsl, reembolsoId, pago, obligacion, reembolso.monto(), correlacion));

            return new SalidaEjecucion(reembolsoId, "APROBADO", obligacion.id(), estadoNuevo);
        });
    }

    public record SalidaEjecucion(UUID reembolsoId, String estado, UUID obligacionId, String estadoObligacion) {}
}
