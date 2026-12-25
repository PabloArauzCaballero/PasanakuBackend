package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** Piezas de {@link ConsumoDeAportes} que no son su flujo: el aviso de rechazo y la cuenta del plan de la custodia. */
final class AvisosDeAportes {

    /** Marca durable por pago ({@code evento_consumido}, id = pagoId): se le contesto que no a {@code aportes}. */
    private static final String MARCA_DE_RECHAZO = "nucleo-financiero.aporte-rechazado";

    private AvisosDeAportes() {}

    /**
     * {@code true} si a ese pago ya se le contesto que no, y se le vuelve a contestar lo mismo: a la persona se le dijo que no
     * se le cobro nada, asi que aunque ahora le alcance no se debita.
     */
    static boolean repetirElRechazo(Outbox outbox, Consumidos marcas, DSLContext dsl, AporteCobrado aporte) {
        boolean rechazado = !dsl.fetch(
                        "SELECT 1 FROM nucleo_financiero.evento_consumido WHERE id_evento = ? AND consumidor = ?",
                        aporte.pagoId(),
                        MARCA_DE_RECHAZO)
                .isEmpty();
        if (rechazado) {
            rechazar(outbox, marcas, dsl, aporte);
        }
        return rechazado;
    }

    /**
     * AP-CU12-01 como hecho, no como excepcion: una excepcion dejaba el aporte {@code PAGADO} en {@code aportes} sin que el
     * dinero se hubiera movido, y el contenedor de Kafka terminaba descartando el evento tras agotar los reintentos. El
     * evento queda marcado como consumido (el reproceso no repite el aviso) y {@code aportes} lo compensa de forma
     * idempotente por {@code pagoId}.
     *
     * <p>El motivo es UNO solo, falte saldo, la billetera no este operativa o de ahi no pueda salir dinero: queda en la bitacora, que lee mucha gente.
     */
    static ConsumoDeAportes.Salida rechazar(Outbox outbox, Consumidos marcas, DSLContext dsl, AporteCobrado aporte) {
        marcas.registrar(dsl, aporte.pagoId(), MARCA_DE_RECHAZO);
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

    static ErrorDeNegocio sinCuenta(String mensaje, AporteCobrado aporte) {
        return new ErrorDeNegocio(CodigoError.de(12, 2), mensaje, detalle(aporte));
    }

    /** Identificadores, nunca importes ni datos de personas (regla 90.2). */
    static Map<String, Object> detalle(AporteCobrado aporte) {
        return Map.of(
                "pagoId",
                aporte.pagoId().toString(),
                "obligacionId",
                aporte.obligacionId().toString());
    }
}
