package bo.aportaya.grupos.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * R8-18 · lo que la reconciliacion de cuotas necesita saber de `aportes`: cuantas cuotas tiene un periodo que `grupos` tiene
 * ABIERTO. Se pregunta por contrato; este servicio no lee el esquema de aportes (invariante 11).
 *
 * <p>El productor es `aportes`: {@code GET /aportes/periodos/{periodoId}/cuotas} ({@code consultarCuotasDelPeriodo}, solo
 * {@code SERVICIO_GRUPOS}): el conteo de obligaciones vigentes del periodo. R8-20: se devuelve el CONTEO y no un «tiene / no
 * tiene», porque el que decide si alcanza es `grupos`, que sabe cuantos cupos ocupados tiene que haber. La implementacion de
 * produccion es {@code CuotasDelPeriodoPorHttp}, con tiempo maximo y circuit breaker.
 */
public interface CuotasDelPeriodo {

    /**
     * Las cuotas vigentes del periodo (cero o mas). {@code empty} si aportes no contesto, contesto otra cosa o no hay
     * credencial: quien pregunta no supone nada.
     */
    Optional<Integer> generadas(UUID periodoId);
}
