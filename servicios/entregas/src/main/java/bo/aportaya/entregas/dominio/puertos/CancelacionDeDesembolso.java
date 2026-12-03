package bo.aportaya.entregas.dominio.puertos;

import java.util.UUID;

/**
 * R10-23 · pedirle al proveedor de pagos que cancele una orden que ya le llego, ANTES de liberar la entrega.
 *
 * <p>Una orden que salio hacia el proveedor (tiene un intento PENDIENTE o TIMEOUT) puede pagarse tarde: anularla de
 * nuestro lado y emitir otra seria pagar dos veces. Solo una cancelacion CONFIRMADA por el proveedor libera la
 * entrega. Se llama FUERA de la transaccion (invariante 6) con una clave de idempotencia por orden: pedirlo dos veces
 * es la misma cancelacion. Ante la duda —sin respuesta, error, timeout— el resultado es {@link Resultado#DESCONOCIDA}
 * y nada se libera.
 */
public interface CancelacionDeDesembolso {

    Respuesta cancelar(UUID ordenId, UUID proveedorId, String claveIdempotencia);

    enum Resultado {
        /** El proveedor confirma que la orden NO se ejecuto y ya no se ejecutara. Trae su referencia. */
        CONFIRMADA,
        /** El proveedor no la cancela (ya la ejecuto o esta en curso): puede haber pago. */
        RECHAZADA,
        /** No se sabe: sin respuesta, error o timeout. La anulacion queda pendiente. */
        DESCONOCIDA
    }

    /** {@code referencia} solo con CONFIRMADA: es la prueba que queda en la orden. */
    record Respuesta(Resultado resultado, String referencia) {

        public static Respuesta desconocida() {
            return new Respuesta(Resultado.DESCONOCIDA, null);
        }
    }
}
