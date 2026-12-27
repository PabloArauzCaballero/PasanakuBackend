package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-192 · un movimiento de billetera visto desde el mayor: cuanto, cuando y con que asiento quedo, si quedo. */
public record MovimientoDelLibro(
        UUID transaccionId,
        long secuencia,
        String tipo,
        Dinero importe,
        OffsetDateTime ocurridoEn,
        SituacionContable situacion,
        ClaseDeOperacion clase,
        UUID operacionId,
        Optional<Asiento> asiento) {

    public record Asiento(UUID id, long numero) {}

    /** Un renglon del resumen: cuantos movimientos de ese tipo quedaron asi y por cuanto, en una sola moneda. */
    public record Grupo(String tipo, SituacionContable situacion, long cantidad, Dinero importe) {}
}
