package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
    Respuesta retener(Apartado apartado, String clave);

    /** Con la identidad de servicio: desde aca el vencimiento ya no libera la retencion. */
    Respuesta marcarEjecucionPendiente(UUID retencionId, String clave);

    /** Con la identidad de servicio: ejecuta la retencion y la asienta a favor de la obligacion con aliados. */
    Respuesta pagar(UUID retencionId, String clave);

    /** Con el token de la persona (titular de la retencion): la devuelve a su disponible. */
    Respuesta liberar(UUID retencionId, String clave);

    /**
     * Si esta compra llego a apartar saldo, cuando la respuesta se perdio. Con la identidad de servicio: el pedido original
     * lleva el token de la persona y su confirmacion, que no se guardan, asi que no se puede repetir solo.
     */
    Consulta consultar(UUID compraId);

    /** Solo {@code NINGUNA} dice que no se aparto nada; todo lo que no se entiende es {@code NO_DISPONIBLE}. */
    record Consulta(Hallazgo hallazgo, Optional<UUID> retencionId, Optional<OffsetDateTime> expiraEn, String codigo) {

        public enum Hallazgo {
            APARTADA,
            /** Se aparto y ya se devolvio, o vencio. */
            DEVUELTA,
            NINGUNA,
            NO_DISPONIBLE
        }

        public static Consulta de(Hallazgo hallazgo, String codigo) {
            return new Consulta(hallazgo, Optional.empty(), Optional.empty(), codigo);
        }
    }

    /**
     * Lo que se aparta y la prueba de que la persona lo confirmo. El negocio lo agrega el adaptador desde la compra.
     *
     * @param claveDeCompra la {@code Idempotency-Key} de la persona: a esa clave quedo ligada la confirmacion
     * @param evidenciaMfa la confirmacion con segundo factor, si la mando. Nucleo la verifica y la consume; publicidad
     *     solo la pasa: no la guarda, no la registra y no decide con ella
     */
    record Apartado(
            UUID compraId,
            UUID cuentaBilleteraId,
            BigDecimal monto,
            String moneda,
            OffsetDateTime expiraEn,
            UUID publicacionId,
            String claveDeCompra,
            Optional<String> evidenciaMfa) {

        /** El vencimiento en UTC: el recien calculado y el releido de la base (con el huso del proceso) son el mismo pedido. */
        public Apartado {
            expiraEn = expiraEn.withOffsetSameInstant(ZoneOffset.UTC);
        }

        /** Sin la evidencia ni la billetera: un log de este record no puede entregarlas (regla 90.2.1). */
        @Override
        public String toString() {
            return "Apartado[compraId=" + compraId + "]";
        }
    }

    enum Resultado {
        HECHO,
        /** Nucleo dijo que no hay disponible (AP-CU13-01). */
        SALDO_INSUFICIENTE,
        /** La retencion ya esta cerrada (AP-CU13-03): otra operacion (o el vencimiento) gano. */
        YA_CERRADA,
        /** Falta confirmar la compra con el segundo factor (AP-CU13-12): no se aparto nada. */
        SIN_CONFIRMACION,
        /** La confirmacion vencio, ya se uso o es de otra compra (AP-CU13-13): no se aparto nada. */
        CONFIRMACION_INVALIDA,
        /** Otra regla de nucleo lo rechazo; no se reintenta. */
        RECHAZADA,
        NO_DISPONIBLE
    }

    /**
     * {@code referenciaId} es la retencion (al retener) o la transaccion (al pagar), cuando aplica. {@code codigo} es con que
     * dijo que no: el de nucleo o el estado HTTP, para que Operaciones sepa donde mirar.
     */
    record Respuesta(
            Resultado resultado, Optional<UUID> referenciaId, Optional<OffsetDateTime> expiraEn, String codigo) {

        public static Respuesta hecho(UUID id, OffsetDateTime expiraEn) {
            return new Respuesta(Resultado.HECHO, Optional.ofNullable(id), Optional.ofNullable(expiraEn), "");
        }

        public static Respuesta de(Resultado resultado) {
            return de(resultado, "SIN_RESPUESTA");
        }

        public static Respuesta de(Resultado resultado, String codigo) {
            return new Respuesta(resultado, Optional.empty(), Optional.empty(), codigo);
        }
    }
}
