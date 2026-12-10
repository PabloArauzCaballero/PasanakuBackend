package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.Map;
import java.util.UUID;

/**
 * Los dos hechos que {@link ConsumoDeAportes} publica por outbox, armados en un solo lugar: {@code aporte_aplicado} (el dinero
 * se movio) y {@code aporte_no_aplicado} (el saldo no alcanzo y {@code aportes} compensa). Solo identificadores e importes con
 * su moneda: nada de datos de personas (regla 90.2).
 */
final class AvisosDeAportes {

    private AvisosDeAportes() {}

    static EventoDominio aplicado(AporteCobrado aporte, DestinoDelCobro hacia, UUID transaccionId, UUID asientoId) {
        return new EventoDominio(
                "nucleo_financiero.aporte_aplicado",
                "obligacion_aporte",
                aporte.obligacionId(),
                Map.of(
                        "pagoId", aporte.pagoId().toString(),
                        "obligacionId", aporte.obligacionId().toString(),
                        "grupoId", aporte.grupoId().toString(),
                        "transaccionId", transaccionId.toString(),
                        "asientoId", asientoId.toString(),
                        "monto", aporte.monto().toString(),
                        "moneda", aporte.monto().moneda().name(),
                        // garantia lo lee para anotar el ingreso en su fondo (H1.S2.M1c). Campo sumado.
                        "destino", hacia.name()),
                aporte.correlationId());
    }

    /**
     * AP-CU12-01 como hecho, no como excepcion: una excepcion dejaba el aporte {@code PAGADO} en {@code aportes} sin que el
     * dinero se hubiera movido. El evento queda marcado como consumido y {@code aportes} lo compensa de forma idempotente.
     */
    static EventoDominio noAplicado(AporteCobrado aporte) {
        return new EventoDominio(
                "nucleo_financiero.aporte_no_aplicado",
                "obligacion_aporte",
                aporte.obligacionId(),
                Map.of(
                        "pagoId", aporte.pagoId().toString(),
                        "obligacionId", aporte.obligacionId().toString(),
                        "grupoId", aporte.grupoId().toString(),
                        "monto", aporte.monto().toString(),
                        "moneda", aporte.monto().moneda().name(),
                        "motivo", "SALDO_INSUFICIENTE",
                        "codigo", CodigoError.de(12, 1).valor()),
                aporte.correlationId());
    }
}
