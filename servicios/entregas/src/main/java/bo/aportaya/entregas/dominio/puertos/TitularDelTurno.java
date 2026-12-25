package bo.aportaya.entregas.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * Si el turno todavia tiene dueño, y quien es. Lo afirma {@code grupos} en el momento de preguntar: la copia local
 * ({@code turno_del_grupo}) conserva a quien se retiro, y pagarle seria darle la bolsa Y la devolucion de lo que aporto.
 *
 * <p>Se pregunta FUERA de toda transaccion, al fondear y otra vez justo antes de ordenar el pago. Alcanza con eso: el periodo
 * se recauda despues de abrir, y {@code grupos} no deja retirarse a nadie mientras su turno esta abierto (AP-CU65-04).
 */
public interface TitularDelTurno {

    /** {@code participanteId} vacio: el turno no tiene dueño (se retiro, fue expulsado o el cupo quedo libre). */
    record Respuesta(Optional<UUID> participanteId) {}

    /** Vacio si {@code grupos} no respondio o no conoce ese turno: quien pregunta no paga (denegar por omision). */
    Optional<Respuesta> delTurno(UUID turnoId);
}
