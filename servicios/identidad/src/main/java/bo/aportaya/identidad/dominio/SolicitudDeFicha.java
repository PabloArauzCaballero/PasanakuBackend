package bo.aportaya.identidad.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** CU-08 · el pedido de cargar la ficha de una cuenta interna que no la tiene. */
public record SolicitudDeFicha(
        UUID id,
        UUID usuarioId,
        Optional<String> usuarioNombre,
        String departamento,
        String cargo,
        String motivo,
        String estado,
        UUID pedidaPor,
        Optional<String> pedidaPorNombre,
        OffsetDateTime pedidaEn) {

    /** Una cuenta con cargo interno vigente y sin ficha. */
    public record CuentaSinFicha(UUID usuarioId, String nombre, List<String> roles) {}

    public boolean pendiente() {
        return "PENDIENTE".equals(estado);
    }
}
