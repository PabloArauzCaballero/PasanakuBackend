package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReversaDePagoRepositorio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** R8-25 · el hecho {@code aportes.aporte_revertido}: la cuota volvio a deberse. {@code notificaciones} le avisa a quien pago. */
final class AvisoDeAporteRevertido {

    private AvisoDeAporteRevertido() {}

    static EventoDominio de(
            DSLContext dsl,
            PagoRepositorio pagos,
            ReversaDePagoRepositorio reversas,
            TransaccionReversada e,
            UUID pagoId,
            UUID obligacionId,
            String estadoDeLaObligacion) {
        return new EventoDominio(
                "aportes.aporte_revertido",
                "obligacion_aporte",
                obligacionId,
                Map.of(
                        "pagoId", pagoId.toString(),
                        "obligacionId", obligacionId.toString(),
                        "transaccionOriginalId", e.transaccionOriginalId().toString(),
                        "monto", e.monto().toString(),
                        "moneda", e.monto().moneda().name(),
                        "estadoDeLaObligacion", estadoDeLaObligacion,
                        "canal", reversas.canalDe(dsl, pagoId),
                        "usuarioId",
                                pagos.quienPago(dsl, pagoId).map(UUID::toString).orElse("")),
                e.correlationId());
    }
}
