package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio.AporteAplicado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * El hecho {@code nucleo_financiero.reembolso_aplicado}: la plata de un cobro ya volvio a la billetera de quien pago.
 *
 * <p>Lleva tambien el cobro original (transaccion e importe). Llega por otro tema que {@code aporte_aplicado}, sin orden entre
 * ellos: con esos datos garantia puede descontarlo aunque todavia no haya visto el cobro.
 */
final class AvisoDeReembolsoAplicado {

    static final String TIPO = "nucleo_financiero.reembolso_aplicado";

    private AvisoDeReembolsoAplicado() {}

    static EventoDominio de(
            ReembolsoEjecutado r, AporteAplicado cobro, BigDecimal montoOriginal, UUID transaccionDevolucionId) {
        // El tipo con que se cobro dice de que billetera salio ahora: solo el recargo que fue al fondo es RECARGO_MORA.
        var destino = DestinoDelCobro.FONDO_GARANTIA.tipoTransaccion.equals(cobro.tipo())
                ? DestinoDelCobro.FONDO_GARANTIA
                : DestinoDelCobro.GRUPO;
        return new EventoDominio(
                TIPO,
                "reembolso",
                r.reembolsoId(),
                Map.of(
                        "reembolsoId", r.reembolsoId().toString(),
                        "pagoId", r.pagoId().toString(),
                        "grupoId", r.grupoId().toString(),
                        "transaccionOriginalId", cobro.transaccionId().toString(),
                        "transaccionDevolucionId", transaccionDevolucionId.toString(),
                        "montoOriginal",
                                Dinero.de(montoOriginal, r.monto().moneda()).toString(),
                        "monto", r.monto().toString(),
                        "moneda", r.monto().moneda().name(),
                        "destino", destino.name()),
                r.correlationId());
    }
}
