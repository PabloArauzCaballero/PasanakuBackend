package bo.aportaya.grupos.dominio.puertos;

import bo.aportaya.grupos.dominio.OrdenPorCalificacion;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-137 · ADR-059 · Lo que {@code grupos} necesita de {@code transparencia} para fijar el orden de cobro al iniciar un
 * grupo: la calificacion vigente de cada ocupante, con los factores que la explican. Se pregunta por contrato; este
 * servicio no lee el esquema de transparencia (regla 98.1.1).
 *
 * <p>El productor real es {@code transparencia}: {@code GET /reputacion/calificaciones/de-personas}
 * ({@code consultarCalificacionesParaOrden}, solo la identidad de servicio {@code SERVICIO_GRUPOS}). La implementacion
 * de produccion es {@code CalificacionesPorHttp}, con tiempo maximo, circuit breaker y fallo cerrado.
 */
public interface CalificacionesParaOrden {

    /**
     * La calificacion de CADA persona pedida, o {@code empty} si la respuesta no llego entera (caida, circuito abierto,
     * 403, cuerpo ilegible, alguien sin responder o alguien que no se pidio). Nunca un mapa a medias: con un hueco no
     * se ordena, y nadie queda «sin historial» porque la red fallo.
     */
    Optional<Map<UUID, OrdenPorCalificacion.Calificacion>> de(Collection<UUID> usuarios);
}
