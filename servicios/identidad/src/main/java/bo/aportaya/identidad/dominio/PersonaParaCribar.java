package bo.aportaya.identidad.dominio;

import java.time.LocalDate;
import java.util.UUID;

/** Lo unico que cumplimiento necesita para comparar a alguien con las listas (condicion 125). El nacimiento puede faltar. */
public record PersonaParaCribar(UUID usuarioId, String nombreCompleto, LocalDate nacimiento) {
    @Override
    public String toString() {
        return "PersonaParaCribar[" + usuarioId + "]";
    }
}
