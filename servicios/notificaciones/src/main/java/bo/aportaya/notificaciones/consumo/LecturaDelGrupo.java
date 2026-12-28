package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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

    /**
     * El reparto al terminar el pasanaku. La plata ya esta en el saldo de la persona. Puede haber varios del mismo grupo: ningun
     * texto dice que es el total.
     */
    static List<Aviso> reparto(JsonNode cuerpo, UUID agregado) {
        String tipo =
                switch (LecturaDeMovimientos.texto(cuerpo, "tipo")) {
                    case "COMPLETA_BOLSA" -> "REPARTO_COMPLETA_BOLSA";
                    case "DEVOLUCION" -> "REPARTO_DEVOLUCION";
                    default -> throw new IllegalArgumentException("tipo de reparto fuera del pacto");
                };
        return LecturaDeMovimientos.deDinero(tipo, "usuarioId", "transaccionId", cuerpo, agregado);
    }

    /** Soporte o Riesgos frenaron una votacion: uno por integrante. El evento no trae quien fue ni por que, y el aviso tampoco. */
    static List<Aviso> votacionFrenada(JsonNode cuerpo) {
        String que =
                switch (LecturaDeMovimientos.texto(cuerpo, "tipo")) {
                    case "TRASPASO_CUPO" -> "cambiar quién ocupa un lugar";
                    case "DISOLUCION" -> "terminar el grupo antes de tiempo";
                    default -> throw new IllegalArgumentException("tipo de votacion fuera del pacto");
                };
        JsonNode personas = cuerpo.path("usuarioIds");
        if (!personas.isArray()) {
            throw new IllegalArgumentException("usuarioIds no cumple el pacto");
        }
        Map<String, String> variables = Map.of(
                "grupo", LecturaDeMovimientos.texto(cuerpo, "grupoNombre").strip(), "que", que);
        Set<UUID> unicas = new LinkedHashSet<>();
        personas.forEach(p -> unicas.add(UUID.fromString(p.asText())));
        return unicas.stream()
                .map(p -> new Aviso("VOTACION_FRENADA", p, variables))
                .toList();
    }

    private static LocalDate dia(JsonNode c, String campo) {
        try {
            return LocalDate.parse(LecturaDeMovimientos.texto(c, campo));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException(campo + " no se puede leer", ilegible);
        }
    }

    /**
     * Los turnos de un grupo recien ordenado: un aviso por persona, con todos los suyos. Un evento con UN solo turno es un
     * cambio de titular (el grupo mas chico tiene tres cupos): quienes lo acordaron ya lo saben.
     */
    static List<Aviso> turnos(JsonNode cuerpo) {
        JsonNode turnos = cuerpo.path("turnos");
        if (!turnos.isArray()) {
            throw new IllegalArgumentException("turnos no cumple el pacto");
        }
        if (turnos.size() <= 1) {
            return List.of();
        }
        Map<UUID, TreeSet<Integer>> porPersona = new LinkedHashMap<>();
        for (JsonNode turno : turnos) {
            int numero = turno.path("numero").asInt();
            if (numero < 1 || numero > turnos.size()) {
                throw new IllegalArgumentException("El numero de turno no cumple el pacto");
            }
            if (turno.hasNonNull("titularUsuarioId")) { // pacto v1: sin el usuario no se adivina de quien es
                porPersona
                        .computeIfAbsent(LecturaDeMovimientos.uuid(turno, "titularUsuarioId"), u -> new TreeSet<>())
                        .add(numero);
            }
        }
        List<Aviso> avisos = new ArrayList<>();
        porPersona.forEach((usuario, suyos) -> avisos.add(new Aviso(
                "TURNO_ASIGNADO",
                usuario,
                Map.of("turno", VariablesDelAviso.enumerar(suyos), "total", String.valueOf(turnos.size())))));
        return avisos;
    }
}
