package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.ResolucionRepositorio.Resolucion;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** El cierre a mano de una orden, tal como lo ve Tesoreria. */
public record VistaDeCierre(
        UUID id,
        UUID ordenId,
        String desenlace,
        String comprobante,
        String motivo,
        String estado,
        UUID solicitadaPor,
        OffsetDateTime solicitadaEn,
        Optional<UUID> resueltaPor,
        Optional<OffsetDateTime> resueltaEn,
        Optional<String> motivoDescarte,
        Optional<OffsetDateTime> confirmadaTardeEn) {

    static VistaDeCierre de(Resolucion r) {
        return new VistaDeCierre(
                r.id(),
                r.ordenId(),
                r.desenlace(),
                r.comprobante(),
                r.motivo(),
                r.estado(),
                r.solicitadaPor(),
                r.solicitadaEn(),
                r.resueltaPor(),
                r.resueltaEn(),
                r.motivoDescarte(),
                r.confirmacionTardiaEn());
    }
}
