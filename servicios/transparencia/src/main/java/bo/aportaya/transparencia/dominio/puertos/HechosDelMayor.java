package bo.aportaya.transparencia.dominio.puertos;

import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Los hechos de dinero de un grupo en un periodo, tal como los tiene el mayor (nucleo-financiero, regla 91.1.5), y
 * cuantas excepciones de conciliacion siguen abiertas (R-BIL-12). F1.L5.M22: quien sella ya no los manda en el cuerpo.
 *
 * <p>Contrato esperado del dueno (F4.L5.M52, todavia no existe): {@code GET /contabilidad/grupos/{grupoId}/hechos}
 * con {@code desde} y {@code hasta}, solo identidad de servicio. Vacio = no se pudo saber (caido, timeout, 4xx/5xx,
 * cuerpo ilegible): quien sella falla cerrado y no sella.
 */
@FunctionalInterface
public interface HechosDelMayor {

    Optional<HechosDelPeriodo> de(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta);

    record HechosDelPeriodo(List<Hecho> hechos, int excepcionesDeConciliacionAbiertas) {}
}
