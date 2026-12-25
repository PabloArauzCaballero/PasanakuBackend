package bo.aportaya.cumplimiento.cribados.dominio;

import java.util.UUID;

/**
 * Puerto hacia publicidad: si una persona abrio, cargo o envio el expediente de un negocio (E7, CU-143). Sostiene los cuatro
 * ojos de una coincidencia. {@link Respuesta#SIN_SABER} no es «no intervino»: quien pregunta tiene que frenar.
 */
public interface ParticipacionEnExpediente {

    enum Respuesta {
        INTERVINO,
        NO_INTERVINO,
        SIN_SABER
    }

    Respuesta de(UUID socioId, UUID usuarioId);
}
