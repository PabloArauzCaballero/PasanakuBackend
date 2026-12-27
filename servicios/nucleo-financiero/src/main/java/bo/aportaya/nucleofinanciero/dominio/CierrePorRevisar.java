package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-215 · un grupo que termino y no quedo en cero, o que todavia no se pudo repartir. */
public record CierrePorRevisar(UUID id, UUID grupoId, Motivo motivo, Dinero queda, OffsetDateTime recibidoEn) {

    public enum Motivo {
        FALTA_EL_ASIENTO_DE_UNA_ENTREGA,
        /** El banco devolvio el pago de un turno que tiene dueño: hasta que se le pague, los demas esperan. */
        FALTA_PAGAR_UNA_ENTREGA_DEVUELTA,
        QUEDA_PLATA_SIN_DUENO
    }
}
