package bo.aportaya.organizador.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * H1.S2.M3 (BOLA, regla 90.1.3) · si QUIEN LLAMA administra ese grupo. Lo afirma {@code grupos}, dueno de la
 * pertenencia (regla 98.1): {@code organizador} no lee su base. El permiso global {@code ORGANIZADOR} dice que el rol
 * puede operar ALGUN grupo; esto dice que es el de ESTE. Se pregunta FUERA de toda transaccion.
 *
 * <p>Vacio = {@code grupos} no respondio (red, 4xx, 5xx, circuito abierto, respuesta ilegible): quien pregunta falla
 * CERRADO con 503 reintentable, nunca con un "si" supuesto ni con un "no" que parezca definitivo.
 */
public interface AdministradoresDeGrupo {

    /** {@code true} solo si grupos confirma que quien llama administra ESE grupo. */
    Optional<Boolean> administra(UUID grupoId);

    /** Respuesta de tres valores para quien decide en el caso de uso (lote1); el actor lo fija el token de la llamada. */
    enum Respuesta {
        ADMINISTRA,
        NO_ADMINISTRA,
        SIN_RESPUESTA
    }

    /** Misma pregunta que {@link #administra}, con la ausencia de respuesta como valor explicito. */
    default Respuesta consultar(UUID grupoId, UUID usuarioId) {
        return administra(grupoId)
                .map(si -> si ? Respuesta.ADMINISTRA : Respuesta.NO_ADMINISTRA)
                .orElse(Respuesta.SIN_RESPUESTA);
    }
}
