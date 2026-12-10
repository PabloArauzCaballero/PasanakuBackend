package bo.aportaya.organizador.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * H1.S1.M2 (BOLA) · si QUIEN LLAMA administra ese grupo. Lo afirma {@code grupos}, dueno de la pertenencia (regla 98.1):
 * {@code organizador} no lee su base. El permiso {@code ORGANIZADOR} dice que el rol puede operar ALGUN grupo; esto dice que
 * es el de ESTE. Se pregunta FUERA de toda transaccion.
 *
 * <p>Vacio = {@code grupos} no respondio (red, 5xx, circuito abierto, respuesta ilegible): quien pregunta falla CERRADO
 * con 503 reintentable, nunca con un "si" supuesto ni con un "no" que parezca definitivo.
 */
public interface AdministracionDelGrupo {

    /** {@code true} solo si grupos confirma que quien llama es administrador ACTIVO de ese grupo. */
    Optional<Boolean> administra(UUID grupoId);
}
