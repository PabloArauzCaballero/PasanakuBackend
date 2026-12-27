package bo.aportaya.publicidad.enlaces.aplicacion;

import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** El sitio publico donde se ven las paginas de enlaces (ADR-089). Vacio es valido: no hay direccion para compartir. */
@Component
public class ConfiguracionDePaginas {

    private final String base;

    public ConfiguracionDePaginas(@Value("${aportaya.enlaces.url-paginas:}") String base) {
        this.base = ConfiguracionDeEnlaces.validarBase(base == null ? "" : base.trim());
    }

    public Optional<String> url(String codigo) {
        return base.isEmpty() ? Optional.empty() : Optional.of(base + "/p/" + codigo);
    }
}
