package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/**
 * El saldo del pozo de un grupo segun el MAYOR (H3.S1.M5, regla 91.1.5), preguntado a {@code nucleo-financiero}.
 *
 * <p>Contrato (pacto {@code aportes-nucleo-financiero-saldo-del-pozo}): {@code saldoDelPozo(grupoId, moneda) -> Dinero >= 0 en
 * esa moneda}. {@code aportes} no puede leer la base de {@code nucleo-financiero} (regla 98.1.1): lo pregunta. Vacio
 * significa que el dueno no respondio o respondio algo fuera del pacto (red, timeout, circuito abierto, 4xx/5xx, cuerpo
 * ilegible, otra moneda u otro grupo): quien pregunta NO avanza, porque «confirmado» es dinero y no se inventa.
 */
public interface SaldoDelPozoDelMayor {

    Optional<Dinero> de(UUID grupoId, Moneda moneda);
}
