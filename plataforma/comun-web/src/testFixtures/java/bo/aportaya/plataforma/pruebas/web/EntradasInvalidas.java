package bo.aportaya.plataforma.pruebas.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Los pedidos mal hechos que se pueden armar mirando una operacion del contrato: de a un defecto por pedido. */
final class EntradasInvalidas {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String LIMITE = "multipart/form-data; boundary=a";

    /** Un pedido y que tiene de malo. {@code tipo} nulo: sin cuerpo. */
    record Pedido(
            String operacion,
            String defecto,
            String metodo,
            String ruta,
            Map<String, String> cabeceras,
            byte[] cuerpo) {}

    private final ContratoDelServicio contrato;
    private final List<Pedido> pedidos = new ArrayList<>();

    private EntradasInvalidas(ContratoDelServicio contrato) {
        this.contrato = contrato;
    }

    static List<Pedido> de(ContratoDelServicio contrato) {
        var todas = new EntradasInvalidas(contrato);
        contrato.operaciones().forEach(todas::agregar);
        return todas.pedidos;
    }

    private void agregar(ContratoDelServicio.Operacion op) {
        Object base = op.esquemaDelCuerpo() == null ? null : contrato.ejemplo(op.esquemaDelCuerpo());
        byte[] cuerpo = base == null ? null : json(base);
        pedir(op, "ninguno", Map.of(), Map.of(), base == null ? null : ContratoDelServicio.JSON, cuerpo);
        for (var parametro : op.parametros()) {
            boolean enLaRuta = "path".equals(parametro.lugar());
            valoresDeTexto(enLaRuta).forEach((defecto, valor) -> {
                String que = parametro.lugar() + " " + parametro.nombre() + ": " + defecto;
                var cambio = Map.of(parametro.nombre(), valor);
                boolean cabecera = "header".equals(parametro.lugar());
                if (!cabecera || !valor.startsWith("%")) {
                    pedir(
                            op,
                            que,
                            cabecera ? Map.of() : cambio,
                            cabecera ? cambio : Map.of(),
                            base == null ? null : ContratoDelServicio.JSON,
                            cuerpo);
                }
            });
        }
        if ("GET".equals(op.metodo())) {
            return;
        }
        cuerposRotos((defecto, tipo, datos) -> pedir(op, "cuerpo " + defecto, Map.of(), Map.of(), tipo, datos));
        if (base != null) {
            contrato.cadaCampo(op.esquemaDelCuerpo(), (camino, esquema) -> valoresDeCampo(esquema)
                    .forEach((defecto, valor) -> {
                        Object copia = JSON.convertValue(base, Object.class);
                        if (poner(copia, camino, valor)) {
                            pedir(
                                    op,
                                    "campo " + camino + ": " + defecto,
                                    Map.of(),
                                    Map.of(),
                                    ContratoDelServicio.JSON,
                                    json(copia));
                        }
                    }));
        }
    }

    private static Map<String, String> valoresDeTexto(boolean enLaRuta) {
        Map<String, String> valores = new LinkedHashMap<>();
        valores.put("byte nulo", "%00");
        valores.put("no es UTF-8", "%ff");
        valores.put("otro tipo", "no-es");
        valores.put("larguisimo", "x".repeat(3000));
        valores.put("numero enorme", "9".repeat(30));
        if (!enLaRuta) {
            valores.put("vacio", "");
            valores.put("año de nueve cifras", codificar("+999999999-12-31"));
            valores.put("instante de nueve cifras", codificar("+999999999-12-31T23:59:59Z"));
            valores.put("entero al borde", "2147483647");
        }
        return valores;
    }

    private interface CuerpoRoto {
        void con(String defecto, String tipo, byte[] datos);
    }

    private static void cuerposRotos(CuerpoRoto visita) {
        Map.of(
                        "vacio",
                        "",
                        "sin cerrar",
                        "{",
                        "lista",
                        "[]",
                        "nulo",
                        "null",
                        "texto",
                        "\"x\"",
                        "hondo",
                        "[".repeat(20_000),
                        "no es UTF-8",
                        "{\"a\":\"\u00ff\"}")
                .forEach((defecto, texto) ->
                        visita.con(defecto, ContratoDelServicio.JSON, texto.getBytes(StandardCharsets.ISO_8859_1)));
        visita.con("de otro tipo", "text/plain", new byte[] {'x'});
        visita.con("envio sin limite", "multipart/form-data", new byte[] {'{', '}'});
        visita.con("envio con otro limite", LIMITE, "--b\r\n\r\nx\r\n--b--".getBytes(StandardCharsets.US_ASCII));
        visita.con("envio sin partes", LIMITE, "--a--\r\n".getBytes(StandardCharsets.US_ASCII));
        visita.con(
                "envio con texto por archivo",
                LIMITE,
                "--a\r\nContent-Disposition: form-data; name=\"archivo\"\r\n\r\nx\r\n--a--\r\n"
                        .getBytes(StandardCharsets.US_ASCII));
    }

    private static Map<String, Object> valoresDeCampo(Map<String, Object> esquema) {
        Map<String, Object> valores = new LinkedHashMap<>();
        valores.put("nulo", null);
        valores.put("vacio", "");
        valores.put("byte nulo", "a\u0000b");
        valores.put("caracter partido", "\ud800");
        valores.put("larguisimo", "x".repeat(20_000));
        valores.put("objeto", Map.of("a", 1));
        valores.put("lista con nulo", java.util.Collections.singletonList(null));
        valores.put("numero enorme", new java.math.BigInteger("9".repeat(40)));
        String formato = String.valueOf(esquema.get("format"));
        if (formato.startsWith("date")) {
            valores.put("año de nueve cifras", "+999999999-12-31" + (formato.equals("date") ? "" : "T23:59:59Z"));
            valores.put("año cero", "0000-01-01" + (formato.equals("date") ? "" : "T00:00:00Z"));
        } else if ("[string]".equals("[" + esquema.get("type") + "]")) {
            valores.put("exponente", "1e999999999");
            valores.put("importe de catorce enteros", "99999999999999.99");
        }
        return valores;
    }

    @SuppressWarnings("unchecked")
    private static boolean poner(Object raiz, List<Object> camino, Object valor) {
        Object actual = raiz;
        for (int i = 0; i < camino.size(); i++) {
            boolean ultimo = i == camino.size() - 1;
            if (camino.get(i) instanceof Integer n && actual instanceof List<?> lista && n < lista.size()) {
                if (ultimo) {
                    ((List<Object>) lista).set(n, valor);
                    return true;
                }
                actual = lista.get(n);
            } else if (camino.get(i) instanceof String clave && actual instanceof Map<?, ?> mapa) {
                if (ultimo) {
                    ((Map<String, Object>) mapa).put(clave, valor);
                    return true;
                }
                actual = mapa.get(clave);
            } else {
                return false;
            }
        }
        return false;
    }

    private void pedir(
            ContratoDelServicio.Operacion op,
            String defecto,
            Map<String, String> enLaDireccion,
            Map<String, String> enCabeceras,
            String tipo,
            byte[] cuerpo) {
        String ruta = op.ruta();
        List<String> consulta = new ArrayList<>();
        Map<String, String> cabeceras = new LinkedHashMap<>();
        for (var p : op.parametros()) {
            String normal = String.valueOf(contrato.ejemplo(p.esquema()));
            switch (p.lugar()) {
                case "path" ->
                    ruta = ruta.replace(
                            "{" + p.nombre() + "}", enLaDireccion.getOrDefault(p.nombre(), codificar(normal)));
                case "query" ->
                    consulta.add(p.nombre() + "=" + enLaDireccion.getOrDefault(p.nombre(), codificar(normal)));
                case "header" -> cabeceras.put(p.nombre(), enCabeceras.getOrDefault(p.nombre(), normal));
                default -> {
                    // cookies: ningun contrato las usa
                }
            }
        }
        if (tipo != null) {
            cabeceras.put("Content-Type", tipo);
        }
        String direccion = consulta.isEmpty() ? ruta : ruta + "?" + String.join("&", consulta);
        pedidos.add(new Pedido(op.nombre(), defecto, op.metodo(), direccion, cabeceras, cuerpo));
    }

    private static String codificar(String texto) {
        return URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static byte[] json(Object valor) {
        try {
            return JSON.writeValueAsBytes(valor);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            // Un caracter partido no se puede escribir como UTF-8: va escapado, que es como lo mandaria un cliente.
            try {
                return new ObjectMapper()
                        .configure(
                                com.fasterxml.jackson.core.json.JsonWriteFeature.ESCAPE_NON_ASCII.mappedFeature(), true)
                        .writeValueAsBytes(valor);
            } catch (com.fasterxml.jackson.core.JsonProcessingException otra) {
                throw new IllegalStateException(otra);
            }
        }
    }
}
