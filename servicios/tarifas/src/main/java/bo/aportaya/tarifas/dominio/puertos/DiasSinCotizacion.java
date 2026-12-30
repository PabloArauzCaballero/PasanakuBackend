package bo.aportaya.tarifas.dominio.puertos;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

/** Que dias tienen operaciones esperando una cotizacion para medirse. Lo sabe {@code cumplimiento}. */
public interface DiasSinCotizacion {

    /** Vacio = no se pudo saber; no es lo mismo que «ningun dia». */
    Optional<Set<LocalDate>> pendientes();
}
