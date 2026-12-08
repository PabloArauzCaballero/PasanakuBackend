package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.nucleofinanciero.dominio.ConfirmacionDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.ConfirmacionDeRecarga.EstadoEnBanco;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Confirmaciones externas autenticadas; las llamadas ocurren fuera de la transaccion. */
public interface ProveedorDeRecargas {

    /**
     * Abre el cobro en el proveedor y devuelve el QR que la persona tiene que pagar, si el proveedor
     * emite uno. Idempotente por {@code referencia}: pedirlo dos veces devuelve el MISMO QR.
     */
    Optional<CobroQr> solicitar(UUID referencia, Dinero monto);

    Confirmacion consultar(UUID referencia);

    /**
     * El cobro que emite el banco, con el monto exacto (U1). Por defecto delega en {@link #solicitar}, asi los
     * dobles existentes siguen compilando. Idempotente por referencia.
     */
    default CobroEmitido emitirCobro(SolicitudDeCobro solicitud) {
        var qr = solicitar(solicitud.referencia(), solicitud.monto());
        return new CobroEmitido(
                solicitud.referencia(),
                qr.map(CobroQr::contenido),
                solicitud.venceEn(),
                qr.map(c -> "PRUEBA".equals(c.origen())).orElse(false));
    }

    /**
     * La consulta al banco en el vocabulario del dominio. Por defecto traduce {@link #consultar}; lo que el banco
     * dice y no se reconoce es un error, no un PENDIENTE (nunca se interpreta por conveniencia).
     */
    default ConfirmacionDeRecarga consultarEnBanco(UUID referencia) {
        var c = consultar(referencia);
        return switch (EstadoEnBanco.de(c.estado())) {
            case PENDIENTE -> ConfirmacionDeRecarga.pendiente(referencia);
            case RECHAZADO -> ConfirmacionDeRecarga.rechazado(referencia, null);
            case PAGADO ->
                ConfirmacionDeRecarga.pagado(referencia, c.monto(), c.transaccionProveedor(), c.liquidadaEn());
        };
    }

    record SolicitudDeCobro(UUID referencia, Dinero monto, OffsetDateTime venceEn) {}

    record CobroEmitido(UUID referencia, Optional<String> payloadQr, OffsetDateTime venceEn, boolean simulado) {}

    record Confirmacion(
            UUID referencia, UUID transaccionProveedor, Dinero monto, String estado, OffsetDateTime liquidadaEn) {}

    /**
     * El QR dinamico de una orden. {@code contenido} es el texto que se codifica en el QR, tal como lo
     * entrega el proveedor; {@code origen} dice si lo emitio un banco ({@code BANCO}) o el doble de
     * prueba ({@code PRUEBA}), que no se puede pagar desde ningun banco.
     */
    record CobroQr(String contenido, String origen) {
        public static final int LARGO_MAXIMO = 512;

        public CobroQr {
            if (contenido == null || contenido.isBlank() || contenido.length() > LARGO_MAXIMO) {
                throw new IllegalArgumentException("El contenido del QR esta vacio o excede " + LARGO_MAXIMO + ".");
            }
            if (!"BANCO".equals(origen) && !"PRUEBA".equals(origen)) {
                throw new IllegalArgumentException("Origen de QR desconocido.");
            }
        }
    }
}
