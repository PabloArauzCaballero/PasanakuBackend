package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.Optional;
import java.util.UUID;

/**
 * A quien le aplica un dia no habil.
 *
 * <p>Un feriado de alcance {@code GRUPO} sin grupo no aplica a nadie y aplica a
 * todos a la vez: por eso el ambito y su referencia van juntos o no van.
 */
public enum AlcanceDeCalendario {
    NACIONAL,
    DEPARTAMENTAL,
    PLATAFORMA,
    GRUPO;

    /** El que nombra la peticion. Uno que no existe es un dato mal cargado, no una falla. */
    public static AlcanceDeCalendario de(String nombre) {
        for (AlcanceDeCalendario alcance : values()) {
            if (alcance.name().equals(nombre)) {
                return alcance;
            }
        }
        throw new ErrorDeDominio("Ese alcance de feriado no existe.");
    }

    public boolean completoCon(Optional<UUID> referencia) {
        return this == GRUPO ? referencia.isPresent() : true;
    }
}
