package bo.aportaya.cumplimiento.cribados.dominio;

import java.util.Optional;

/** De donde salen los {@link CriteriosDeCotejo}. Sin ellos no se coteja: nunca se da a nadie por limpio. */
public record CriteriosDelCribado(Optional<CriteriosDeCotejo> configurados) {

    public CriteriosDeCotejo exigir() {
        return configurados.orElseThrow(() -> new FuenteDeListas.ListasNoDisponibles(
                "Falta la configuracion reservada del cribado en este ambiente"));
    }

    @Override
    public String toString() {
        return "CriteriosDelCribado[" + (configurados.isPresent() ? "configurados" : "sin configurar") + "]";
    }
}
