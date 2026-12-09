package bo.aportaya.garantia.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * H1.S2.M3 (BOLA) · si QUIEN LLAMA administra ese grupo. Lo afirma {@code grupos}, dueno de la pertenencia (regla 98.1):
 * {@code garantia} no lee su base. Un permiso global ({@code GRUPO_ADMINISTRAR}) dice que el rol puede administrar
 * ALGUN grupo; esto dice que es el de ESTE. Se pregunta FUERA de toda transaccion.
 *
 * <p>Vacio = {@code grupos} no respondio (red, 5xx, circuito abierto, respuesta ilegible): quien pregunta falla CERRADO
 * con 503 reintentable, nunca con un "si" supuesto ni con un "no" que parezca definitivo.
 */
public interface AdministracionDelGrupo {

    /** {@code true} solo si grupos confirma que quien llama es administrador ACTIVO de ese grupo. */
    Optional<Boolean> administra(UUID grupoId);
}
