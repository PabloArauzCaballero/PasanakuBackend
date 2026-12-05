package bo.aportaya.publicidad.socios.aplicacion;

import java.util.UUID;

/**
 * Puerto hacia el organismo de respuesta de CU-141 (Ola 1, lote L2: responder una reseña una sola vez, con el texto
 * filtrado de contacto). Brecha L1-B6: ese organismo no esta en esta rama; {@code RespuestaDeResenaTransitoria} es el
 * adaptador DECLARADO que lo cumple en la base hasta que se mergee, y se reemplaza por el de CU-141 sin tocar CU-150.
 */
public interface RespuestaDeResena {

    enum Desenlace {
        RESPONDIDA,
        YA_RESPONDIDA,
        NO_EXISTE
    }

    /** {@code clave}: la Idempotency-Key de la respuesta; la misma clave sobre la misma reseña es la misma respuesta. */
    Desenlace responder(org.jooq.DSLContext dsl, UUID socioId, UUID resenaId, String texto, UUID quien, String clave);
}
