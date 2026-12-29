package bo.aportaya.publicidad.socios.dominio;

import java.util.UUID;

/**
 * Puerto hacia {@code cumplimiento.consultarFrenoDeContraparte}: si el negocio tiene, ahora, una coincidencia confirmada sin liberar.
 * Los avisos llegan despues; esto se pregunta en el momento, y la respuesta no se guarda.
 */
public interface FrenoEnCumplimiento {

    enum Respuesta {
        LIBRE,
        FRENADO,
        SIN_SABER
    }

    Respuesta de(UUID socioId);
}
