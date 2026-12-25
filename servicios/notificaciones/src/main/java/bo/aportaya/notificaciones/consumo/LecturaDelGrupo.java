package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Que avisa el arranque de un grupo. El evento trae todo: no se le pregunta nada a {@code grupos}. */
final class LecturaDelGrupo {

    private LecturaDelGrupo() {}

    /**
     * {@code grupos.grupo_iniciado}: uno por persona, aunque tenga dos cupos. Un evento anterior al pacto no trae el nombre del
     * grupo ni de quien es cada cupo: no se avisa a nadie.
     */
    static List<Aviso> completo(JsonNode cuerpo) {
        JsonNode cupos = cuerpo.path("cupos");
        if (!cupos.isArray()) {
            throw new IllegalArgumentException("cupos no cumple el pacto");
        }
        Set<UUID> personas = new LinkedHashSet<>();
        for (JsonNode cupo : cupos) {
            if (cupo.hasNonNull("usuarioId")) {
                personas.add(LecturaDeMovimientos.uuid(cupo, "usuarioId"));
            }
        }
        if (personas.isEmpty() || !cuerpo.hasNonNull("grupoNombre")) {
            return List.of();
        }
        int total = cuerpo.path("cuposTotales").asInt();
        if (total < personas.size()) {
            throw new IllegalArgumentException("cuposTotales no cumple el pacto");
        }
        Map<String, String> variables = Map.of(
                "grupo",
                LecturaDeMovimientos.texto(cuerpo, "grupoNombre").strip(),
                "cupos",
                Integer.toString(total),
                "fecha_inicio",
                VariablesDelAviso.fecha(dia(cuerpo.path("periodo"), "fechaInicio")));
        return personas.stream()
                .map(p -> new Aviso("GRUPO_COMPLETO", p, variables))
                .toList();
    }

    private static LocalDate dia(JsonNode c, String campo) {
        try {
            return LocalDate.parse(LecturaDeMovimientos.texto(c, campo));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException(campo + " no se puede leer", ilegible);
        }
    }
}
