package bo.aportaya.entregas.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * B-34 (EJEC10) · Si quien consulta integra un grupo, y con que participacion. Lo afirma {@code grupos}, dueno de la
 * pertenencia (invariante 11): {@code entregas} no lee su base. Se pregunta FUERA de toda transaccion.
 */
public interface ParticipacionEnGrupo {

    /** Lo que contesto grupos sobre quien consulta. */
    record Respuesta(boolean integra, UUID participanteId) {
        public static Respuesta noIntegra() {
            return new Respuesta(false, null);
        }
    }

    /** Vacio si {@code grupos} no respondio (red, 5xx, 4xx, circuito abierto): quien pregunta falla cerrado. */
    Optional<Respuesta> deQuienConsulta(UUID grupoId);
}
