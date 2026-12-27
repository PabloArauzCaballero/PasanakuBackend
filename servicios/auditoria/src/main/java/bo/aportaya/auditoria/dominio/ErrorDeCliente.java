package bo.aportaya.auditoria.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * CU-189 · Un error de la app, del sitio o del backoffice, ya limpio.
 *
 * <p>No existe un campo para el mensaje del error, a proposito: «no se encontro a Juana Perez» es un mensaje valido. Lo
 * que queda es la clase del error, la pantalla y los pasos del codigo. El cliente ya limpia; aca se limpia de nuevo,
 * porque la ruta es publica y cualquiera puede escribirle.
 */
public record ErrorDeCliente(
        String superficie,
        String version,
        String plataforma,
        String pantalla,
        String tipo,
        Optional<String> codigo,
        List<String> pasos,
        UUID sesionId,
        Optional<String> correlacion,
        int veces) {

    private static final int PASOS = 8;
    private static final int LARGO_DE_PASO = 160;
    private static final String IDENTIFICADOR = ":id";

    /** Un tramo de la direccion que nombra una pantalla: letras y guiones. Con numeros es el dato de alguien. */
    private static final Pattern TRAMO = Pattern.compile("[a-z]+(-[a-z]+)*|:id");
    /** Largo de cualquier palabra de una pantalla real; un token de solo letras es mas largo. */
    private static final int LARGO_DE_TRAMO = 40;

    /** funcion (archivo:linea:columna). Sin esquema, sin host y sin parametros. */
    private static final Pattern PASO =
            Pattern.compile("[A-Za-z0-9_$.<>\\[\\]-]{1,80} \\([A-Za-z0-9_./-]{1,100}(:\\d{1,7}){0,2}\\)");
    /** Seis cifras seguidas ya pueden ser un documento, un telefono o una cuenta. Las de :linea:columna no cuentan. */
    private static final Pattern CIFRAS = Pattern.compile("(?<!:)(?<!\\d)\\d{6,}");
    /** La huella que el build le pone al nombre: cambia en cada version y partiria el mismo error en muchos. */
    private static final Pattern HUELLA_DE_BUILD = Pattern.compile("-[A-Za-z0-9_-]{8}(?=\\.(js|mjs|css))");

    public static ErrorDeCliente limpio(
            String superficie,
            String version,
            String plataforma,
            String pantalla,
            String tipo,
            Optional<String> codigo,
            List<String> pasos,
            UUID sesionId,
            Optional<String> correlacion,
            int veces) {
        return new ErrorDeCliente(
                superficie,
                version,
                plataforma,
                pantallaSinDatos(pantalla),
                tipo,
                codigo,
                pasos.stream()
                        .filter(p -> PASO.matcher(p).matches())
                        .map(p -> CIFRAS.matcher(p).replaceAll("#"))
                        .map(p -> p.length() > LARGO_DE_PASO ? p.substring(0, LARGO_DE_PASO) : p)
                        .limit(PASOS)
                        .toList(),
                sesionId,
                correlacion,
                veces);
    }

    static String pantallaSinDatos(String ruta) {
        String sinParametros = ruta.split("[?#]", 2)[0];
        String limpia = java.util.Arrays.stream(sinParametros.split("/"))
                .filter(t -> !t.isEmpty())
                .limit(8)
                .map(t -> t.length() <= LARGO_DE_TRAMO && TRAMO.matcher(t).matches() ? t : IDENTIFICADOR)
                .collect(Collectors.joining("/", "/", ""));
        return limpia.length() > 120 ? limpia.substring(0, 120) : limpia;
    }

    /**
     * Que errores son «el mismo»: superficie, clase, codigo, pantalla y el archivo donde ocurrio. Sin la version ni los
     * numeros de linea, que cambian en cada despliegue. Dos fallas distintas de la misma clase en la misma pantalla
     * pueden quedar juntas; partir una misma falla en cada version seria peor: nunca se la veria reaparecer.
     */
    public String huella() {
        String donde = pasos.isEmpty() ? "" : archivoDe(pasos.getFirst());
        String clave = String.join("\n", superficie, tipo, codigo.orElse(""), pantalla, donde);
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La plataforma Java siempre trae SHA-256", e);
        }
    }

    private static String archivoDe(String paso) {
        String dentro = paso.substring(paso.indexOf('(') + 1, paso.length() - 1);
        return HUELLA_DE_BUILD.matcher(dentro.split(":", 2)[0]).replaceAll("");
    }

    public String muestra() {
        return String.join("\n", pasos);
    }
}
