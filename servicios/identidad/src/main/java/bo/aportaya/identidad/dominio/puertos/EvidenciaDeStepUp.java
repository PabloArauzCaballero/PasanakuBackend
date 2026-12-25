package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.ActoDeGobierno;
import java.util.UUID;

/**
 * Validar la evidencia step-up que acompana un acto de gobierno de accesos (GU-11, decision P-7).
 *
 * <p>La evidencia es el JWT que emite {@code POST /sesiones/desafios/{id}/verificacion} con proposito
 * {@code ADMIN}. Puerto porque toca firma, reloj y un registro de un solo uso; el caso de uso solo necesita
 * saber si alcanza o no.
 */
public interface EvidenciaDeStepUp {

    /**
     * {@code true} solo si la evidencia es de {@code actorId}, de proposito {@code ADMIN}, vigente, firmada por
     * identidad, no se uso antes y confirma ESTE acto sobre ESTE recurso (R10-15, step-up v2: {@code aud =
     * aportaya-identidad}, claims {@code acto} y {@code recurso}). Consumirla es parte de validarla: una segunda llamada
     * con la misma evidencia devuelve {@code false}.
     *
     * @param recurso el id sobre el que recae el acto; {@code null} solo en un acto de alta ({@link
     *     ActoDeGobierno#conRecurso()} falso).
     */
    boolean consumir(UUID actorId, String evidencia, ActoDeGobierno acto, UUID recurso);
}
