package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.CostoDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio.Instrumento;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio.Orden;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que CU-10 comprueba antes de escribir, sin tocar la base: la misma solicitud y un
 * medio de fondeo que es de quien dice ser.
 */
final class ReglasDeRecarga {

    private ReglasDeRecarga() {}

    /**
     * Repetir la clave es repetir <b>la misma</b> solicitud. Si cambia el importe, el
     * costo, el medio, el instrumento o la cotizacion aceptada, la clave ya identifica
     * otra cosa y devolver la orden vieja le diria a la persona que pidio lo que no pidio.
     *
     * <p>El medio de una orden anterior a que se guardara (nulo) no se compara: no hay con
     * que.
     */
    static void exigirMismaSolicitud(Orden orden, SolicitudDeRecarga entrada) {
        boolean igual = orden.cuentaId().equals(entrada.cuentaBilleteraId())
                && orden.bruto().equals(entrada.monto())
                && orden.acreditado().equals(CostoDeOperacion.acreditacion(entrada.monto(), entrada.costoProveedor()))
                && orden.instrumentoId().equals(entrada.instrumentoFondeoId())
                && (orden.medio() == null || Objects.equals(orden.medio(), entrada.medio()))
                && orden.cotizacionId().equals(entrada.cotizacionId());
        if (!igual) {
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "La clave de idempotencia ya identifica otra solicitud.");
        }
    }

    /** AP-CU10-03. Un medio de fondeo sin verificar puede no ser de quien dice. */
    static void exigirInstrumentoDelTitular(Optional<Instrumento> instrumento, ContextoSesion ctx) {
        var medio = instrumento.orElseThrow(
                () -> new ErrorDeNegocio(CodigoError.de(10, 3), "Ese medio de fondeo no existe."));
        if (!medio.verificado() || !medio.titularCoincide() || !ctx.usuarioId().equals(medio.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(10, 3), "Ese medio de fondeo no esta verificado a nombre del titular.");
        }
    }

    /** El cobro lo cuenta el proveedor, sobre esta orden, con su referencia y su fecha. El importe lo decide quien llama. */
    static void exigirConfirmacionAutentica(UUID ordenId, Confirmacion confirmacion, OffsetDateTime ahora) {
        if (confirmacion == null
                || !ordenId.equals(confirmacion.referencia())
                || !"CONFIRMADO".equals(confirmacion.estado())
                || confirmacion.monto() == null
                || confirmacion.transaccionProveedor() == null
                || confirmacion.liquidadaEn() == null
                || confirmacion.liquidadaEn().isAfter(ahora.plusSeconds(30))) {
            throw new ErrorDeNegocio(
                    CodigoError.de(10, 5), "Falta la confirmacion autentica del proveedor para esta recarga.");
        }
    }

    /**
     * Cuando pago la persona: lo que dice el banco, nunca antes de pedir la recarga ni despues de ahora. Un reloj ajeno
     * corrido no puede llevar el pago a otro mes.
     */
    static OffsetDateTime fechaDelPago(Orden orden, Confirmacion confirmacion, OffsetDateTime ahora) {
        OffsetDateTime dicha = confirmacion.liquidadaEn().withOffsetSameInstant(ZoneOffset.UTC);
        if (dicha.isAfter(ahora)) {
            return ahora;
        }
        return dicha.isBefore(orden.solicitadaEn()) ? orden.solicitadaEn() : dicha;
    }
}
