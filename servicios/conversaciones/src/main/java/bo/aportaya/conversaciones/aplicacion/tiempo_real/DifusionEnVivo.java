package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import java.util.UUID;

/**
 * El puerto de salida del fan-out (CU-153, ADR-071 §4): «en la conversacion X hay un evento con version V». Lo llama
 * el consumidor de {@code aportaya.conversaciones.evento_publicado} (todas las replicas, cada una con su grupo) y lo
 * implementan los sockets abiertos en esta replica. No lleva contenido: cada socket lee el evento del feed con la
 * autorizacion de su persona (R0 H-7), asi un evento publicado nunca decide quien lo ve.
 */
public interface DifusionEnVivo {

    /** {@code clienteId} y {@code socioId} pueden ser nulos (aviso local tras un {@code enviar}). */
    void alPublicarse(UUID conversacionId, long version, UUID clienteId, UUID socioId);
}
