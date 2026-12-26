package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Un retiro como lo ve su titular: cuanto, en que estado y hacia donde, con el destino ya enmascarado. */
public record MiRetiro(
        UUID ordenId,
        String estado,
        Dinero solicitado,
        Dinero costo,
        Dinero neto,
        OffsetDateTime solicitadoEn,
        Optional<OffsetDateTime> resueltoEn,
        String entidadFinanciera,
        String enmascarado) {

    /** El ultimo devuelto: desde donde sigue la pagina siguiente. */
    public record Cursor(OffsetDateTime solicitadoEn, UUID ordenId) {}
}
