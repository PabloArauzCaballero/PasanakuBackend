package bo.aportaya.organizador.dominio;

import java.util.UUID;

/**
 * Si quien llama administra un grupo, preguntado a {@code grupos} (que es el dueno de ese dato, regla 98.1.1).
 *
 * <p>Es el contrato de {@code GET /grupos/{grupoId}/administrador/propio}: contesta solo por el dueno del token que
 * viaja en la llamada, asi que no hay manera de preguntar por otra persona. Que alguien tenga el permiso
 * {@code ORGANIZADOR} no lo hace administrador de ESTE grupo: sin esta pregunta cualquiera programaba, aprobaba o
 * anotaba tareas de un grupo ajeno (BOLA, regla 90.1.3).
 *
 * <p><b>Regla del consumidor:</b> lo que no sea un 200 entendible es {@link Respuesta#SIN_RESPUESTA}, y quien
 * consume falla cerrado. "No pude saber si administra" jamas se lee como "administra".
 */
public interface AdministradoresDeGrupo {

    enum Respuesta {
        ADMINISTRA,
        NO_ADMINISTRA,
        SIN_RESPUESTA
    }

    /** {@code usuarioId} es quien llama: el adaptador no lo envia (lo identifica el token), los dobles si lo usan. */
    Respuesta consultar(UUID grupoId, UUID usuarioId);
}
