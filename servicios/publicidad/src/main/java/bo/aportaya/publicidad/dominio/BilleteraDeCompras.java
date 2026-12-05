package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que la compra a un aliado (CU-139, CORR-C H5) le pide a {@code nucleo-financiero}, por su contrato 1.9.0. La plata
 * NUNCA pasa por publicidad: retener, marcar, pagar y liberar los hace el dueno del saldo (regla 98.1.1).
 *
 * <p>Cada respuesta distingue tres cosas: lo hizo, lo RECHAZO por una regla (definitivo, no se reintenta) o NO SE PUDO
 * SABER (red, timeout, 5xx, circuito abierto). La tercera nunca se lee como exito: quien decide con ella deja la compra
 * en el estado que permite reintentar con la misma clave (falla cerrado).
 */
public interface BilleteraDeCompras {

    /** Con el token de la persona: nucleo verifica que la billetera sea suya y personal. */
    Respuesta retener(
            UUID cuentaBilleteraId,
            BigDecimal monto,
            String moneda,
            UUID compraId,
            OffsetDateTime expiraEn,
            String clave);

    /** Con la identidad de servicio: desde aca el vencimiento ya no libera la retencion. */
    Respuesta marcarEjecucionPendiente(UUID retencionId, String clave);

    /** Con la identidad de servicio: ejecuta la retencion y la asienta a favor de la obligacion con aliados. */
    Respuesta pagar(UUID retencionId, String clave);

    /** Con el token de la persona (titular de la retencion): la devuelve a su disponible. */
    Respuesta liberar(UUID retencionId, String clave);

    enum Resultado {
        HECHO,
        /** Nucleo dijo que no hay disponible (AP-CU13-01). */
        SALDO_INSUFICIENTE,
        /** La retencion ya esta cerrada (AP-CU13-03): otra operacion (o el vencimiento) gano. */
        YA_CERRADA,
        /** Otra regla de nucleo lo rechazo; no se reintenta. */
        RECHAZADA,
        NO_DISPONIBLE
    }

    /** {@code referenciaId} es la retencion (al retener) o la transaccion (al pagar), cuando aplica. */
    record Respuesta(Resultado resultado, Optional<UUID> referenciaId, Optional<OffsetDateTime> expiraEn) {

        public static Respuesta hecho(UUID id, OffsetDateTime expiraEn) {
            return new Respuesta(Resultado.HECHO, Optional.ofNullable(id), Optional.ofNullable(expiraEn));
        }

        public static Respuesta de(Resultado resultado) {
            return new Respuesta(resultado, Optional.empty(), Optional.empty());
        }
    }
}
