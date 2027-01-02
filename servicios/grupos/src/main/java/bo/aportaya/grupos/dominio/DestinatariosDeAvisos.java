package bo.aportaya.grupos.dominio;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Lo que {@code notificaciones} necesita para avisar de un hecho de un grupo (regla 90.1.8: respuesta minima).
 *
 * @param fechaSorteo {@code null} si no hay sorteo
 * @param cancelado el grupo se cancelo: sus cuotas no se recuerdan
 */
public record DestinatariosDeAvisos(
        UUID grupoId,
        String nombre,
        int cuposTotales,
        LocalDate fechaSorteo,
        List<Integrante> integrantes,
        boolean cancelado) {

    public DestinatariosDeAvisos {
        integrantes = List.copyOf(integrantes);
    }

    /** {@code turno} y {@code fechaTurno} van juntos; {@code null} antes del sorteo. */
    public record Integrante(UUID participanteId, UUID usuarioId, Integer turno, LocalDate fechaTurno) {}
}
