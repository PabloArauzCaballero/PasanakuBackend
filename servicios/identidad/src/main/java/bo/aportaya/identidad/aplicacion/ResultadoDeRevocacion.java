package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio.Asignacion;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Como termino el pedido de quitar un rol.
 *
 * @param solicitudId si esta, nada cambio todavia: lo tiene que aprobar otra persona (condicion 268)
 */
public record ResultadoDeRevocacion(
        UUID asignacionId,
        UUID usuarioId,
        String rolCodigo,
        OffsetDateTime revocadaEn,
        int sesionesCerradas,
        boolean yaEstaba,
        Optional<UUID> solicitudId) {

    static ResultadoDeRevocacion hecha(Asignacion a, OffsetDateTime revocadaEn, int sesiones) {
        return new ResultadoDeRevocacion(
                a.id(), a.usuarioId(), a.rolCodigo(), revocadaEn, sesiones, false, Optional.empty());
    }

    static ResultadoDeRevocacion yaEstaba(Asignacion a) {
        return new ResultadoDeRevocacion(
                a.id(), a.usuarioId(), a.rolCodigo(), a.revocadaEn().orElseThrow(), 0, true, Optional.empty());
    }

    static ResultadoDeRevocacion pedida(Asignacion a, UUID solicitud) {
        return new ResultadoDeRevocacion(a.id(), a.usuarioId(), a.rolCodigo(), null, 0, false, Optional.of(solicitud));
    }
}
