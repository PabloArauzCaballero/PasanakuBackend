package bo.aportaya.conversaciones.web.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EventoEnVivo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Los marcos de {@code aportaya.chat.v1} (tiempo-real-v1.md): lectura con lista blanca de campos por tipo y escritura
 * de los marcos del servidor. Un marco ilegible, sin {@code tipo}, de un tipo desconocido o con un campo fuera de su
 * lista es {@link MarcoInvalido} ({@code error AP-RT-01}); nunca se adivina.
 */
final class Marcos {

    static final ObjectMapper JSON = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private static final Map<String, Set<String>> CAMPOS = Map.of(
            "autenticar", Set.of("tipo", "boleto", "reanudar"),
            "enviar", Set.of("tipo", "conversacionId", "mensaje"),
            "leido", Set.of("tipo", "conversacionId", "hastaSecuencia"),
            "escribiendo", Set.of("tipo", "conversacionId"),
            "pong", Set.of("tipo", "n"));
    private static final Set<String> CAMPOS_DEL_MENSAJE =
            Set.of("idCliente", "tipo", "texto", "adjuntoId", "ubicacion");
    private static final Set<String> CAMPOS_DE_UBICACION = Set.of("latitud", "longitud", "etiqueta");
    private static final Set<String> CAMPOS_DE_REANUDAR = Set.of("conversacionId", "version");

    private Marcos() {}

    /** Un marco C→S ya validado contra su lista blanca. */
    record Entrante(String tipo, JsonNode cuerpo) {

        UUID conversacionId() {
            return uuid(cuerpo, "conversacionId");
        }
    }

    record Reanudar(UUID conversacionId, long version) {}

    static final class MarcoInvalido extends RuntimeException {
        MarcoInvalido(String motivo) {
            super(motivo);
        }
    }

    static Entrante leer(String texto) {
        JsonNode nodo;
        try {
            nodo = JSON.readTree(texto);
        } catch (JsonProcessingException ilegible) {
            throw new MarcoInvalido("marco ilegible");
        }
        if (nodo == null || !nodo.isObject() || !nodo.path("tipo").isTextual()) {
            throw new MarcoInvalido("el marco no trae tipo");
        }
        String tipo = nodo.get("tipo").asText();
        Set<String> admitidos = CAMPOS.get(tipo);
        if (admitidos == null) {
            throw new MarcoInvalido("tipo desconocido");
        }
        soloCampos(nodo, admitidos);
        switch (tipo) {
            case "autenticar" -> {
                texto(nodo, "boleto");
                reanudar(nodo, Integer.MAX_VALUE);
            }
            case "enviar" -> {
                uuid(nodo, "conversacionId");
                mensaje(nodo);
            }
            case "leido" -> {
                uuid(nodo, "conversacionId");
                entero(nodo, "hastaSecuencia");
            }
            case "escribiendo" -> uuid(nodo, "conversacionId");
            case "pong" -> entero(nodo, "n");
            default -> throw new MarcoInvalido("tipo desconocido");
        }
        return new Entrante(tipo, nodo);
    }

    static List<Reanudar> reanudar(JsonNode nodo, int maximo) {
        JsonNode lista = nodo.get("reanudar");
        if (lista == null || lista.isNull()) {
            return List.of();
        }
        if (!lista.isArray()) {
            throw new MarcoInvalido("reanudar no es una lista");
        }
        List<Reanudar> salida = new ArrayList<>();
        for (JsonNode r : lista) {
            if (!r.isObject()) {
                throw new MarcoInvalido("reanudar mal formado");
            }
            soloCampos(r, CAMPOS_DE_REANUDAR);
            long version = entero(r, "version");
            if (version < 0) {
                throw new MarcoInvalido("version negativa");
            }
            salida.add(new Reanudar(uuid(r, "conversacionId"), version));
        }
        return salida.size() > maximo ? salida.subList(0, maximo) : salida;
    }

    static MensajeAEnviar mensaje(JsonNode nodo) {
        JsonNode m = nodo.get("mensaje");
        if (m == null || !m.isObject()) {
            throw new MarcoInvalido("falta mensaje");
        }
        soloCampos(m, CAMPOS_DEL_MENSAJE);
        UUID idCliente = uuid(m, "idCliente");
        String tipo = texto(m, "tipo");
        String texto = m.hasNonNull("texto") ? texto(m, "texto") : null;
        UUID adjunto = m.hasNonNull("adjuntoId") ? uuid(m, "adjuntoId") : null;
        BigDecimal latitud = null;
        BigDecimal longitud = null;
        String etiqueta = null;
        JsonNode u = m.get("ubicacion");
        if (u != null && !u.isNull()) {
            if (!u.isObject()) {
                throw new MarcoInvalido("ubicacion mal formada");
            }
            soloCampos(u, CAMPOS_DE_UBICACION);
            latitud = decimal(u, "latitud");
            longitud = decimal(u, "longitud");
            etiqueta = u.hasNonNull("etiqueta") ? texto(u, "etiqueta") : null;
        }
        return new MensajeAEnviar(idCliente, tipo, texto, adjunto, latitud, longitud, etiqueta);
    }

    // ---------------------------------------------------------------- servidor → cliente

    static String listo(UUID usuarioId) {
        return escribir(Map.of("tipo", "listo", "usuarioId", usuarioId, "servidor", RutaDelSocket.SUBPROTOCOLO));
    }

    static String ack(UUID idCliente, UUID mensajeId, long secuencia, long version, boolean repetido) {
        ObjectNode n = JSON.createObjectNode();
        n.put("tipo", "ack");
        n.put("idCliente", idCliente.toString());
        n.put("mensajeId", mensajeId.toString());
        n.put("secuencia", secuencia);
        n.put("version", version);
        n.put("repetido", repetido);
        return n.toString();
    }

    static String error(String codigo, UUID idCliente, String mensaje) {
        ObjectNode n = JSON.createObjectNode();
        n.put("tipo", "error");
        n.put("codigo", codigo);
        if (idCliente != null) {
            n.put("idCliente", idCliente.toString());
        }
        n.put("mensaje", mensaje);
        return n.toString();
    }

    static String evento(EventoEnVivo e) {
        ObjectNode n = JSON.createObjectNode();
        n.put("tipo", "evento");
        n.put("conversacionId", e.conversacionId().toString());
        n.put("version", e.version());
        n.put("tipoEvento", e.tipoEvento());
        if (e.mensajeId() != null) {
            n.put("mensajeId", e.mensajeId().toString());
        }
        if (e.mensaje() != null) {
            n.set("mensaje", JSON.valueToTree(e.mensaje()));
        }
        n.set("datos", JSON.valueToTree(e.datos()));
        n.set("ocurridoEn", JSON.valueToTree(e.ocurridoEn()));
        return n.toString();
    }

    static String escribiendo(UUID conversacionId, String lado) {
        return escribir(Map.of("tipo", "escribiendo", "conversacionId", conversacionId, "lado", lado));
    }

    static String resincronizar(UUID conversacionId) {
        return escribir(
                Map.of("tipo", "resincronizar", "conversacionId", conversacionId, "motivo", "VERSION_FUERA_DEL_FEED"));
    }

    /** ADR-075: solo identificadores. {@code version} viaja solo al operador (a la persona le delataria las notas). */
    static String novedadDeSoporte(UUID ticketId, long secuencia, Long version) {
        ObjectNode n = JSON.createObjectNode();
        n.put("tipo", "novedad_soporte");
        n.put("ticketId", ticketId.toString());
        n.put("secuencia", secuencia);
        if (version != null) {
            n.put("version", version);
        }
        return n.toString();
    }

    static String ping(long n) {
        return escribir(Map.of("tipo", "ping", "n", n));
    }

    // ---------------------------------------------------------------- ayudas

    private static String escribir(Object valor) {
        try {
            return JSON.writeValueAsString(valor);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException(imposible);
        }
    }

    private static void soloCampos(JsonNode nodo, Set<String> admitidos) {
        for (Iterator<String> it = nodo.fieldNames(); it.hasNext(); ) {
            if (!admitidos.contains(it.next())) {
                throw new MarcoInvalido("campo fuera de la lista");
            }
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode v = nodo.get(campo);
        if (v == null || !v.isTextual()) {
            throw new MarcoInvalido("falta " + campo);
        }
        return v.asText();
    }

    private static long entero(JsonNode nodo, String campo) {
        JsonNode v = nodo.get(campo);
        if (v == null || !v.canConvertToLong() || !v.isIntegralNumber()) {
            throw new MarcoInvalido("falta " + campo);
        }
        return v.asLong();
    }

    private static UUID uuid(JsonNode nodo, String campo) {
        try {
            return UUID.fromString(texto(nodo, campo));
        } catch (IllegalArgumentException mal) {
            throw new MarcoInvalido(campo + " no es un uuid");
        }
    }

    private static BigDecimal decimal(JsonNode nodo, String campo) {
        try {
            return new BigDecimal(texto(nodo, campo));
        } catch (NumberFormatException mal) {
            throw new MarcoInvalido(campo + " no es decimal");
        }
    }
}
