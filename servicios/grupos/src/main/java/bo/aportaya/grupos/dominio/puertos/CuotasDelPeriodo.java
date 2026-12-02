package bo.aportaya.grupos.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * R8-18 · lo que la reconciliacion de cuotas necesita saber de `aportes`: si un periodo que `grupos` tiene ABIERTO ya tiene
 * sus cuotas. Se pregunta por contrato; este servicio no lee el esquema de aportes (invariante 11).
 *
 * <p>El productor es `aportes`: {@code GET /aportes/periodos/{periodoId}/recaudo} ({@code consultarRecaudoDelPeriodo}), con la
 * identidad de servicio de grupos: 200 = tiene obligaciones; 422 {@code AP-CU21-05} = no tiene ninguna. La implementacion de
 * produccion es {@code CuotasDelPeriodoPorHttp}, con tiempo maximo y circuit breaker.
 */
public interface CuotasDelPeriodo {

    enum Estado {
        CON_CUOTAS,
        SIN_CUOTAS
    }

    /** {@code empty} si aportes no contesto, contesto otra cosa o no hay credencial: quien pregunta no supone nada. */
    Optional<Estado> delPeriodo(UUID periodoId);
}
