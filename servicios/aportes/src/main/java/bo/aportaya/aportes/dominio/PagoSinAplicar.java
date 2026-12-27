package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-173. {@code monto} vacio: el aviso no traia un importe legible. {@code ordenId} vacio: la orden no existe. */
public record PagoSinAplicar(
        UUID id,
        UUID proveedorId,
        Optional<UUID> ordenId,
        Optional<UUID> obligacionId,
        Optional<UUID> usuarioId,
        Optional<String> referencia,
        Optional<Dinero> monto,
        MotivoSinAplicar motivo,
        String estado,
        OffsetDateTime recibidoEn,
        Optional<OffsetDateTime> resueltoEn) {}
