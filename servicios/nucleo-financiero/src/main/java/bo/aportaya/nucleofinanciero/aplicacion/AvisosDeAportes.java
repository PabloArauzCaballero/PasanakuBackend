package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** Piezas de {@link ConsumoDeAportes} que no son su flujo: el aviso de rechazo y la cuenta del plan de la custodia. */
final class AvisosDeAportes {

    private AvisosDeAportes() {}

    /**
     * AP-CU12-01 como hecho, no como excepcion: una excepcion dejaba el aporte {@code PAGADO} en {@code aportes} sin que el
     * dinero se hubiera movido, y el contenedor de Kafka terminaba descartando el evento tras agotar los reintentos. El
     * evento queda marcado como consumido (el reproceso no repite el aviso) y {@code aportes} lo compensa de forma
     * idempotente por {@code pagoId}.
     *
     * <p>El motivo es UNO solo, falte saldo o no pueda salir dinero de esa billetera: queda en la bitacora, que lee mucha gente.
     */
    static ConsumoDeAportes.Salida rechazar(Outbox outbox, DSLContext dsl, AporteCobrado aporte) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.aporte_no_aplicado",
                        "obligacion_aporte",
                        aporte.obligacionId(),
                        Map.of(
                                "pagoId", aporte.pagoId().toString(),
                                "obligacionId", aporte.obligacionId().toString(),
                                "grupoId", aporte.grupoId().toString(),
                                "monto", aporte.monto().toString(),
                                "moneda", aporte.monto().moneda().name(),
                                "motivo", "DEBITO_NO_APLICADO",
                                "codigo", CodigoError.de(12, 1).valor()),
                        aporte.correlationId()));
        return ConsumoDeAportes.Salida.sinEfecto(ConsumoDeAportes.Resultado.NO_APLICADO);
    }

    /** La cuenta del plan a la que apunta la billetera puente de custodia; sin ella no se asienta (AP-CU24-02). */
    static String codigoDeLaCustodia(
            CuentaBilleteraRepositorio cuentas, UUID cuentaPuente, DSLContext dsl, AporteCobrado aporte) {
        return cuentas.cuentaContableDe(dsl, cuentaPuente)
                .flatMap(id -> Datos.comoSistema(dsl, () -> new CuentaContableRepositorio().codigoDe(dsl, id)))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "La billetera puente de custodia no apunta a una cuenta del plan: el cobro por QR no se asienta.",
                        Map.of(
                                "pagoId", aporte.pagoId().toString(),
                                "obligacionId", aporte.obligacionId().toString())));
    }
}
