package bo.aportaya.plataforma.pruebas.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import org.yaml.snakeyaml.Yaml;

/** El OpenAPI de un servicio, leido para armar pedidos: sus operaciones, y un ejemplo que cumple cada esquema. */
final class ContratoDelServicio {

    static final String JSON = "application/json";
    private static final Set<String> METODOS = Set.of("get", "post", "put", "patch", "delete");
    private static final int HONDO = 6;

    record Parametro(String nombre, String lugar, Map<String, Object> esquema) {}

    record Operacion(
            String nombre,
            String metodo,
            String ruta,
            List<Parametro> parametros,
            Map<String, Object> esquemaDelCuerpo) {}

    private final Map<String, Object> raiz;
    private final String persona;

    private ContratoDelServicio(Map<String, Object> raiz, String persona) {
        this.raiz = raiz;
        this.persona = persona;
    }

    /** {@code persona} es el identificador de ejemplo: con el de la sesion, las rutas «propias» llegan hasta el final. */
    static ContratoDelServicio de(String servicio, String persona) {
        try (InputStream archivo = ContratoDelServicio.class.getResourceAsStream("/openapi/" + servicio + ".yaml")) {
            return new ContratoDelServicio(new Yaml().load(archivo), persona);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    List<Operacion> operaciones() {
        List<Operacion> salida = new ArrayList<>();
        mapa(raiz.get("paths")).forEach((ruta, metodos) -> mapa(metodos).forEach((metodo, crudo) -> {
            if (METODOS.contains(metodo)) {
                var op = mapa(crudo);
                List<Object> parametros = new ArrayList<>(lista(mapa(metodos).get("parameters")));
                parametros.addAll(lista(op.get("parameters")));
                var cuerpo = mapa(
                        mapa(resolver(op.get("requestBody")).get("content")).get(JSON));
                salida.add(new Operacion(
                        String.valueOf(op.get("operationId")),
                        metodo.toUpperCase(Locale.ROOT),
                        ruta,
                        parametros.stream()
                                .map(this::resolver)
                                .map(p -> new Parametro(
                                        (String) p.get("name"), (String) p.get("in"), mapa(p.get("schema"))))
                                .toList(),
                        cuerpo.isEmpty() ? null : mapa(cuerpo.get("schema"))));
            }
        }));
        return salida;
    }

    /** Un valor que cumple el esquema, o algo cercano: alcanza para que el defecto sea uno solo. */
    Object ejemplo(Map<String, Object> esquema) {
        return ejemplo(esquema, 0);
    }

    private Object ejemplo(Map<String, Object> crudo, int hondo) {
        var esquema = resolver(crudo);
        if (hondo > HONDO) {
            return null;
        }
        for (String union : List.of("oneOf", "anyOf")) {
            if (esquema.containsKey(union)) {
                return ejemplo(mapa(lista(esquema.get(union)).get(0)), hondo + 1);
            }
        }
        if (esquema.containsKey("enum")) {
            return lista(esquema.get("enum")).get(0);
        }
        if (esquema.containsKey("allOf") || esquema.containsKey("properties")) {
            Map<String, Object> objeto = new LinkedHashMap<>();
            propiedades(esquema).forEach((clave, de) -> objeto.put(clave, ejemplo(mapa(de), hondo + 1)));
            return objeto;
        }
        return switch (tipo(esquema)) {
            case "object" -> new LinkedHashMap<String, Object>();
            case "array" -> {
                List<Object> uno = new ArrayList<>();
                uno.add(ejemplo(mapa(esquema.get("items")), hondo + 1));
                yield uno;
            }
            case "integer", "number" -> Math.max(1, esquema.get("minimum") instanceof Number n ? n.intValue() : 1);
            case "boolean" -> true;
            default -> texto(esquema);
        };
    }

    private String texto(Map<String, Object> esquema) {
        if (esquema.get("example") instanceof String dado) {
            return dado;
        }
        String patron = String.valueOf(esquema.getOrDefault("pattern", ""));
        switch (String.valueOf(esquema.get("format"))) {
            case "uuid":
                return persona;
            case "date":
                return "2026-06-01";
            case "date-time":
                return "2026-06-01T12:00:00Z";
            case "email":
                return "a@example.test";
            case "uri":
                return "https://example.test/a";
            default:
                if (patron.contains("\\.")) {
                    return "10.00";
                }
                if (patron.contains("591")) {
                    return "+59100009999";
                }
                int minimo = esquema.get("minLength") instanceof Number n ? n.intValue() : 1;
                return "a".repeat(Math.max(minimo, patron.contains("64") ? 64 : minimo));
        }
    }

    /** Cada campo del cuerpo, con el camino hasta el: nombres, y 0 para «el primero de la lista». */
    void cadaCampo(Map<String, Object> esquema, BiConsumer<List<Object>, Map<String, Object>> visita) {
        cadaCampo(esquema, List.of(), visita);
    }

    private void cadaCampo(
            Map<String, Object> crudo, List<Object> camino, BiConsumer<List<Object>, Map<String, Object>> visita) {
        var esquema = resolver(crudo);
        if (camino.size() > HONDO) {
            return;
        }
        if (!camino.isEmpty()) {
            visita.accept(camino, esquema);
        }
        propiedades(esquema).forEach((clave, de) -> cadaCampo(mapa(de), con(camino, clave), visita));
        if (esquema.containsKey("items")) {
            cadaCampo(mapa(esquema.get("items")), con(camino, 0), visita);
        }
    }

    private Map<String, Object> propiedades(Map<String, Object> esquema) {
        Map<String, Object> todas = new LinkedHashMap<>();
        lista(esquema.get("allOf")).forEach(parte -> todas.putAll(propiedades(resolver(parte))));
        todas.putAll(mapa(esquema.get("properties")));
        return todas;
    }

    private static List<Object> con(List<Object> camino, Object paso) {
        List<Object> mas = new ArrayList<>(camino);
        mas.add(paso);
        return mas;
    }

    private static String tipo(Map<String, Object> esquema) {
        Object tipo = esquema.get("type");
        return String.valueOf(tipo instanceof List<?> varios ? varios.get(0) : tipo);
    }

    private Map<String, Object> resolver(Object crudo) {
        var esquema = mapa(crudo);
        while (esquema.get("$ref") instanceof String donde) {
            Map<String, Object> actual = raiz;
            for (String paso : donde.substring(2).split("/")) {
                actual = mapa(actual.get(paso));
            }
            esquema = actual;
        }
        return esquema;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object crudo) {
        return crudo instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> lista(Object crudo) {
        return crudo instanceof List<?> l ? (List<Object>) l : List.of();
    }
}
