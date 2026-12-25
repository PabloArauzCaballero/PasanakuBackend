package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/**
 * Puerto hacia {@code grupos.consultarSiCreoUnGrupo} (S2, dec9 lote5): si una persona creo al menos un grupo. D25
 * elimino el organizador profesional: quien administra un grupo es su creador, y por eso un anunciante de tipo
 * ORGANIZADOR se identifica por el usuario creador.
 *
 * <p>Regla del consumidor: lo que no sea un 200 entendible es {@link Respuesta#SIN_RESPUESTA} y el alta falla cerrado.
 */
public interface CreadoresDeGrupo {

    enum Respuesta {
        CREO,
        NO_CREO,
        SIN_RESPUESTA
    }

    Respuesta creoUnGrupo(UUID usuarioId);
}
