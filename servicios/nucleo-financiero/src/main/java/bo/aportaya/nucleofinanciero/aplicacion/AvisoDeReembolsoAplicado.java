package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio.AporteAplicado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * El hecho {@code nucleo_financiero.reembolso_aplicado}: la plata de un cobro ya volvio a la billetera de quien pago.
 *
 * <p>Lleva tambien el cobro original (transaccion e importe). Llega por otro tema que {@code aporte_aplicado}, sin orden entre
 * ellos: con esos datos garantia puede descontarlo aunque todavia no haya visto el cobro.
 */
final class AvisoDeReembolsoAplicado {

    static final String TIPO = "nucleo_financiero.reembolso_aplicado";

    /**
     * De que billetera sale ahora la plata: la que la recibio al cobrar. No se deduce del tipo de la transaccion: el recargo de
     * quien espero tambien es RECARGO_MORA y fue a la del grupo. {@code FONDO_GARANTIA} es la de sistema, anterior a D34.
     */
    private static final Set<String> BILLETERAS_DEL_FONDO = Set.of("FONDO_GRUPO", "FONDO_GARANTIA");

    private AvisoDeReembolsoAplicado() {}

    static EventoDominio de(
            ReembolsoEjecutado r, AporteAplicado cobro, BigDecimal montoOriginal, UUID transaccionDevolucionId) {
        var destino = BILLETERAS_DEL_FONDO.contains(cobro.tipoDeCuentaDestino())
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
