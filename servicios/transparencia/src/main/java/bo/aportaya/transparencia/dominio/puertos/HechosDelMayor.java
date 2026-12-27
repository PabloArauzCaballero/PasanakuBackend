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
 * <p>Contrato del dueno: {@code GET /contabilidad/grupos/{grupoId}/hechos} con {@code desde} y {@code hasta} (a lo sumo
 * 366 dias) y {@code .../hechos/primero}, solo identidad de servicio. Vacio = no se pudo saber (caido, timeout, 5xx,
 * cuerpo ilegible): quien sella falla cerrado, no sella y puede reintentar. Un dueno que RECHAZA el pedido es otra cosa y
 * sale como {@link HechosRechazados}: reintentar lo mismo no lo arregla.
 */
@FunctionalInterface
public interface HechosDelMayor {

    Optional<HechosDelPeriodo> de(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta);

    /** Desde cuando hay hechos del grupo. Vacio = no se pudo saber; un grupo sin hechos es {@link PrimerHecho#ninguno}. */
    default Optional<PrimerHecho> primero(UUID grupoId) {
        return Optional.empty();
    }

    record PrimerHecho(Optional<OffsetDateTime> ocurridoEn) {
        public static PrimerHecho ninguno() {
            return new PrimerHecho(Optional.empty());
        }
    }

    record HechosDelPeriodo(List<Hecho> hechos, int excepcionesDeConciliacionAbiertas) {}
}
