package bo.aportaya.garantia.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * R19-02 · de quien (usuario) es un participante. El expediente de CU-25 se abre contra una PERSONA
 * ({@code registro_incumplimiento.usuario_id}, NOT NULL) y el hecho que llega de {@code aportes} solo trae el
 * {@code participanteId}: la pertenencia participante -> usuario la afirma {@code grupos} (regla 98.1, no se lee su base).
 *
 * <p>Vacio = no se sabe (dependido caido, participante inexistente): quien pregunta no abre nada y deja que el broker
 * reintente. Nunca se completa con un usuario supuesto.
 *
 * <p><b>Sin adaptador de produccion todavia</b>: {@code grupos} no expone esta operacion. Hasta que exista, el consumidor
 * automatico se habilita con {@code aportaya.garantia.expediente-automatico.habilitado} (por omision {@code false}) y se
 * verifica contra un doble en tres niveles (regla 65). Ver el REPORTE de EJEC-19b.
 */
public interface TitularDelParticipante {

    Optional<UUID> usuarioDe(UUID participanteId);
}
