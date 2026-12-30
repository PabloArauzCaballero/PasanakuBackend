package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio.AporteVigente;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.Map;
import java.util.UUID;

/**
 * CU-215 · {@code nucleo_financiero.aporte_cerrado}. El {@code motivo} viaja solo cuando la cuota NO vuelve con el reparto porque
 * su devolucion quedo pendiente (CU-245): quien no lo lee se comporta como antes.
 */
final class AporteCerradoEvento {

    private AporteCerradoEvento() {}

    static EventoDominio de(UUID grupoId, AporteVigente aporte, UUID correlacion) {
        if (aporte.conRestitucion()) {
            return new EventoDominio(
                    "nucleo_financiero.aporte_cerrado",
                    "transaccion_billetera",
                    aporte.aporteId(),
                    Map.of(
                            "pagoId", aporte.pagoId().toString(),
                            "grupoId", grupoId.toString(),
                            "motivo", "APORTE_EN_RESTITUCION"),
                    correlacion);
        }
        return new EventoDominio(
                "nucleo_financiero.aporte_cerrado",
                "transaccion_billetera",
                aporte.aporteId(),
                Map.of("pagoId", aporte.pagoId().toString(), "grupoId", grupoId.toString()),
                correlacion);
    }
}
