package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import java.util.UUID;

/**
 * «El ticket X cambio» hacia los sockets de soporte abiertos en esta replica (ADR-075 §3). Sin contenido: quien lo
 * recibe pide lo nuevo por REST, donde se valida su permiso.
 */
public interface DifusionDeSoporte {

    void alActualizarse(Novedad novedad);

    /** {@code visibleParaPersona} es falso en notas y actos internos: la persona ni se entera de que ocurrieron. */
    record Novedad(UUID ticketId, UUID personaId, long secuencia, long version, boolean visibleParaPersona) {}
}
