package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-215 · lo que le corresponde a una persona de un grupo que termino, y si ya se le pago. */
public record PagoDeReparto(
        UUID id,
        UUID grupoId,
        Tipo tipo,
        UUID referenciaId,
        UUID usuarioId,
        Dinero monto,
        String estado,
        Optional<Espera> espera,
        OffsetDateTime creadoEn,
        Optional<OffsetDateTime> pagadoEn) {

    public enum Tipo {
        /** El turno cobro menos que la bolsa completa: {@code referenciaId} es su entrega. */
        COMPLETA_BOLSA,
        /** Se retiro sin haber cobrado: {@code referenciaId} es su solicitud de retiro. */
        DEVOLUCION
    }

    public enum Espera {
        SIN_PLATA_EN_EL_GRUPO,
        SIN_BILLETERA
    }
}
