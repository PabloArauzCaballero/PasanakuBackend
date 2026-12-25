package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.EventoDeDespliegue;
import bo.aportaya.auditoria.dominio.EventoDeRespaldo;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Iterator;
import java.util.Optional;
import java.util.Set;

/**
 * Reads the signed {@code cargaUtil} into a domain event with a whitelist of fields (rule 96.2.2): an unknown field is
 * rejected, not ignored. Only called after the signature checked out, so a parse error here is a bug in the sender,
 * not an attacker probing.
 */
final class CargaFirmada {

    private static final Set<String> CAMPOS_DE_DESPLIEGUE = Set.of(
            "claveEvento",
            "emitidoEn",
            "servicio",
            "sha",
            "entorno",
            "iniciadoEn",
            "terminadoEn",
            "resultado",
            "desplegadoPor",
            "origen");
    private static final Set<String> CAMPOS_DE_RESPALDO = Set.of(
            "claveEvento",
            "emitidoEn",
            "tipo",
            "origen",
            "archivo",
            "tamanoBytes",
            "sha256",
            "resultado",
            "ocurridoEn",
            "registradoPor");

    private CargaFirmada() {}

    static EventoDeDespliegue despliegue(ObjectMapper mapper, String cargaUtil) {
        JsonNode n = leer(mapper, cargaUtil, CAMPOS_DE_DESPLIEGUE);
        return new EventoDeDespliegue(
                texto(n, "claveEvento"),
                instante(n, "emitidoEn"),
                texto(n, "servicio"),
                opcional(n, "sha"),
                texto(n, "entorno"),
                opcional(n, "iniciadoEn").map(v -> instante(v, "iniciadoEn")),
                instante(n, "terminadoEn"),
                texto(n, "resultado"),
                texto(n, "desplegadoPor"),
                texto(n, "origen"));
    }

    static EventoDeRespaldo respaldo(ObjectMapper mapper, String cargaUtil) {
        JsonNode n = leer(mapper, cargaUtil, CAMPOS_DE_RESPALDO);
        JsonNode tamano = n.get("tamanoBytes");
        if (tamano == null || !tamano.canConvertToLong() || !tamano.isIntegralNumber()) {
            throw new ErrorDeDominio("tamanoBytes tiene que ser un entero");
        }
        return new EventoDeRespaldo(
                texto(n, "claveEvento"),
                instante(n, "emitidoEn"),
                texto(n, "tipo"),
                texto(n, "origen"),
                texto(n, "archivo"),
                tamano.asLong(),
                texto(n, "sha256"),
                texto(n, "resultado"),
                instante(n, "ocurridoEn"),
                texto(n, "registradoPor"));
    }

    private static JsonNode leer(ObjectMapper mapper, String cargaUtil, Set<String> permitidos) {
        JsonNode n;
        try {
            n = mapper.readTree(cargaUtil);
        } catch (JsonProcessingException e) {
            throw new ErrorDeDominio("cargaUtil no es JSON");
        }
        if (n == null || !n.isObject()) {
            throw new ErrorDeDominio("cargaUtil tiene que ser un objeto JSON");
        }
        for (Iterator<String> it = n.fieldNames(); it.hasNext(); ) {
            String campo = it.next();
            if (!permitidos.contains(campo)) {
                throw new ErrorDeDominio("Campo no declarado en cargaUtil: " + campo);
            }
        }
        return n;
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        if (v == null || !v.isTextual()) {
            throw new ErrorDeDominio("Falta " + campo + " o no es texto");
        }
        return v.asText();
    }

    private static Optional<String> opcional(JsonNode n, String campo) {
        JsonNode v = n.get(campo);
        if (v == null || v.isNull()) {
            return Optional.empty();
        }
        if (!v.isTextual() || v.asText().isBlank()) {
            throw new ErrorDeDominio(campo + " tiene que ser texto");
        }
        return Optional.of(v.asText());
    }

    private static Instant instante(JsonNode n, String campo) {
        return instante(texto(n, campo), campo);
    }

    private static Instant instante(String valor, String campo) {
        try {
            return Instant.parse(valor);
        } catch (DateTimeParseException e) {
            throw new ErrorDeDominio(campo + " no es un instante ISO-8601 en UTC");
        }
    }
}
