package bo.aportaya.notificaciones.dominio.puertos;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16 (decisión técnica de la orquestadora, 2026-12-03): a quién avisar de un hecho de un grupo se le PREGUNTA a
 * {@code grupos}, dueño de los cupos, sus titulares y sus turnos. Notificaciones no lee su base (regla 98.1.1).
 *
 * <p>Contrato propuesto: {@code contratos/pactos/grupos-notificaciones-destinatarios-consulta.json}
 * ({@code GET /grupos/{grupoId}/destinatarios-de-avisos} con la credencial {@code SERVICIO_NOTIFICACIONES}).
 */
public interface GruposParaAvisos {

    /**
     * @return vacío si grupos responde que el grupo no existe (404)
     * @throws DuenoNoDisponible si grupos no contesta
     * @throws RespuestaFueraDeContrato si contesta algo que no cumple el pacto
     */
    Optional<Grupo> grupo(UUID grupoId, UUID correlacion);

    /**
     * Lo mínimo para el aviso (respuesta mínima, regla 90.1.8): ni teléfono ni correo ni documento.
     *
     * @param fechaSorteo {@code null} mientras grupos no la tenga fijada
     * @param cancelado el grupo se cancelo: sus cuotas no se recuerdan
     */
    record Grupo(
            UUID grupoId,
            String nombre,
            int cuposTotales,
            LocalDate fechaSorteo,
            List<Integrante> integrantes,
            boolean cancelado) {
        public Grupo {
            integrantes = List.copyOf(integrantes);
        }

        public Grupo(UUID grupoId, String nombre, int cupos, LocalDate fechaSorteo, List<Integrante> integrantes) {
            this(grupoId, nombre, cupos, fechaSorteo, integrantes, false);
        }

        public Optional<Integrante> delParticipante(UUID participanteId) {
            return integrantes.stream()
                    .filter(i -> i.participanteId().equals(participanteId))
                    .findFirst();
        }
    }

    /**
     * Un cupo ocupado.
     *
     * @param turno {@code null} antes del sorteo
     * @param fechaTurno la entrega prevista del periodo de su turno; {@code null} antes del sorteo
     */
    record Integrante(UUID participanteId, UUID usuarioId, Integer turno, LocalDate fechaTurno) {}
}
