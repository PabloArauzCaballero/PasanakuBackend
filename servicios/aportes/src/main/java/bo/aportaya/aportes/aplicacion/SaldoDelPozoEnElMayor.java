package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * F3.S1.M5 · lo CONFIRMADO del pozo de un grupo, leido del MAYOR (regla 91.1.5): el dueño es {@code nucleo-financiero}
 * (regla 98.1.1, este servicio no lee su base). Contrato: {@code saldoDelPozo(grupoId, moneda) → Dinero}, o vacio si el
 * dueño no pudo responder (caido, tiempo agotado, respuesta ilegible): vacio NUNCA se lee como cero.
 *
 * <p>Estado: contrato escrito y probado contra un doble en tres niveles. Falta el adaptador HTTP real y el endpoint del
 * dueño (ver REPORTE de 2026-12-10-dec7-corrimp-a).
 */
public interface SaldoDelPozoEnElMayor {

    Optional<Dinero> saldoDelPozo(UUID grupoId, Moneda moneda);
}
