package bo.aportaya.publicidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-140 · el cursor opaco del catalogo: la posicion de la ultima fila vista, atada al orden y a los filtros con que
 * se emitio (contrato 1.3.0, {@code CursorOpaco}).
 *
 * <p>Es {@code base64url} de cuatro partes separadas por salto de linea: version, orden, huella de los filtros y las
 * claves de la fila (la ultima, el id). Opaco no es secreto: no lleva nada que la persona no haya visto ya en la
 * pagina. Lo que lo hace seguro es que cada clave se vuelve a leer con su tipo (fecha, decimal, entero, UUID) y viaja
 * a la consulta como parametro, nunca como texto.
 *
 * <p>Un cursor ilegible, de otra version, de otro orden o de otros filtros es AP-CU140-05: seguir con el pegaria
 * paginas de dos consultas distintas y la persona veria filas repetidas o perdidas.
 */
public record CursorDelCatalogo(OrdenDelCatalogo orden, String huella, List<Object> claves) {

    /** AP-CU140-05 · CURSOR_INVALIDO. */
    public static final CodigoError INVALIDO = CodigoError.de(140, 5);

    /** El tope del contrato ({@code maxLength: 200}). */
    public static final int LARGO_MAXIMO = 200;

    /**
     * La huella de los siete filtros de CU-140 todos ausentes: la del cursor que devuelve el catalogo de 1.1.0, para
     * que la app pueda seguir paginando por CU-140 sin cambiar de pagina a mitad de camino.
     */
    public static final String HUELLA_SIN_FILTROS = huellaDe(
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    private static final String VERSION = "v1";
    private static final String SEPARADOR = "\n";

    public CursorDelCatalogo {
        Objects.requireNonNull(orden, "orden");
        Objects.requireNonNull(huella, "huella");
        claves = List.copyOf(claves);
        int columnas = orden.claves();
        if (claves.size() != columnas) {
            throw new IllegalArgumentException("el orden " + orden + " ordena por " + columnas + " columnas");
        }
    }

    /** La posicion de la ultima fila de RECIENTES. */
    public static CursorDelCatalogo recientes(String huella, OffsetDateTime desde, UUID id) {
        return new CursorDelCatalogo(OrdenDelCatalogo.RECIENTES, huella, List.of(desde, id));
    }

    /** La posicion de la ultima fila de PRECIO_ASC o PRECIO_DESC. */
    public static CursorDelCatalogo porPrecio(OrdenDelCatalogo orden, String huella, BigDecimal precio, UUID id) {
        return new CursorDelCatalogo(orden, huella, List.of(precio, id));
    }

    /** La posicion de la ultima fila de MEJOR_CALIFICADOS ({@code promedio} es -1 sin resenas). */
    public static CursorDelCatalogo porCalificacion(String huella, BigDecimal promedio, long cantidad, UUID id) {
        return new CursorDelCatalogo(OrdenDelCatalogo.MEJOR_CALIFICADOS, huella, List.of(promedio, cantidad, id));
    }

    /** La posicion de la ultima fila de CERCANIA. */
    public static CursorDelCatalogo porCercania(String huella, int metros, UUID id) {
        return new CursorDelCatalogo(OrdenDelCatalogo.CERCANIA, huella, List.of(metros, id));
    }

    /** El texto que viaja como {@code proximoCursor}. */
    public String codificar() {
        var partes = new ArrayList<String>();
        partes.add(VERSION);
        partes.add(orden.name());
        partes.add(huella);
        for (Object clave : claves) {
            partes.add(texto(clave));
        }
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(String.join(SEPARADOR, partes).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Lee el cursor que mando la persona y exige que sea del orden y de los filtros que pide ahora.
     *
     * @throws ErrorDeNegocio AP-CU140-05 si no se puede leer o no corresponde
     */
    public static CursorDelCatalogo leer(String texto, OrdenDelCatalogo ordenPedido, String huellaPedida) {
        if (texto == null || texto.isEmpty() || texto.length() > LARGO_MAXIMO) {
            throw invalido();
        }
        String[] partes;
        try {
            partes = new String(Base64.getUrlDecoder().decode(texto), StandardCharsets.UTF_8).split(SEPARADOR, -1);
        } catch (IllegalArgumentException e) {
            throw invalido();
        }
        if (partes.length != 3 + ordenPedido.claves()
                || !VERSION.equals(partes[0])
                || !ordenPedido.name().equals(partes[1])
                || !huellaPedida.equals(partes[2])) {
            throw invalido();
        }
        try {
            List<Object> claves = new ArrayList<>();
            switch (ordenPedido) {
                case RECIENTES -> claves.add(OffsetDateTime.ofInstant(Instant.parse(partes[3]), ZoneOffset.UTC));
                case PRECIO_ASC, PRECIO_DESC -> claves.add(decimal(partes[3]));
                case MEJOR_CALIFICADOS -> {
                    claves.add(decimal(partes[3]));
                    long cantidad = Long.parseLong(partes[4]);
                    if (cantidad < 0) {
                        throw invalido();
                    }
                    claves.add(cantidad);
                }
                case CERCANIA -> {
                    int metros = Integer.parseInt(partes[3]);
                    if (metros < 0) {
                        throw invalido();
                    }
                    claves.add(metros);
                }
            }
            claves.add(UUID.fromString(partes[partes.length - 1]));
            return new CursorDelCatalogo(ordenPedido, huellaPedida, claves);
        } catch (RuntimeException e) {
            if (e instanceof ErrorDeNegocio negocio) {
                throw negocio;
            }
            throw invalido();
        }
    }

    /**
     * La posicion despues de la ultima fila de una pagina, con las claves que pide {@code orden} (el id va al final).
     * {@code promedio} es el de orden ({@code -1} sin resenas), para que el cursor compare lo mismo que la consulta.
     */
    public static CursorDelCatalogo despuesDe(
            OrdenDelCatalogo orden,
            String huella,
            OffsetDateTime desde,
            BigDecimal precio,
            BigDecimal promedio,
            long cantidad,
            int metros,
            UUID id) {
        return switch (orden) {
            case RECIENTES -> recientes(huella, desde, id);
            case PRECIO_ASC, PRECIO_DESC -> porPrecio(orden, huella, precio, id);
            case MEJOR_CALIFICADOS -> porCalificacion(huella, promedio, cantidad, id);
            case CERCANIA -> porCercania(huella, metros, id);
        };
    }

    /**
     * La huella de los filtros: los primeros 16 hex del SHA-256 de sus valores ya normalizados (vacio y ausente se
     * distinguen). Cambiar un filtro y reusar el cursor da otra huella y AP-CU140-05.
     */
    public static String huellaDe(Optional<?>... filtros) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (Optional<?> f : filtros) {
                digest.update(f.map(v -> "=" + v).orElse("\u0000").getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0x1f);
            }
            return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 es obligatorio en toda JVM", e);
        }
    }

    private static BigDecimal decimal(String texto) {
        if (!texto.matches("^-?\\d{1,12}(\\.\\d{1,2})?$")) {
            throw invalido();
        }
        return new BigDecimal(texto);
    }

    private static String texto(Object clave) {
        if (clave instanceof OffsetDateTime fecha) {
            return fecha.toInstant().toString();
        }
        if (clave instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return String.valueOf(clave);
    }

    private static ErrorDeNegocio invalido() {
        return new ErrorDeNegocio(INVALIDO, "Esa pagina ya no corresponde a lo que estas viendo. Volve al principio.");
    }
}
