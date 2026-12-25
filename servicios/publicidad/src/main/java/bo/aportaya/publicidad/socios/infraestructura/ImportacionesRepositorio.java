package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Cabecera;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila.ErrorDeCelda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code importacion_catalogo} + filas (CU-144) y lo que crea la confirmacion (pieza PENDIENTE, publicacion BORRADOR).
 * R-PUB-14: filas que cuadran (CHECK), solo se confirma una LISTA (precondicion en el UPDATE), CONFIRMADA o DESCARTADA
 * no cambian mas (trigger). La clave de idempotencia es UNIQUE en la base.
 */
@Component
public class ImportacionesRepositorio {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String CABECERA =
            """
            SELECT id, socio_comercial_id, formato, estado, filas_total, filas_validas, filas_con_error,
                   clave_idempotencia, cargada_por, creada_en, confirmada_en
              FROM publicidad.importacion_catalogo
            """;

    public Optional<Cabecera> porClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(CABECERA + " WHERE clave_idempotencia = ?", clave)
                .map(ImportacionesRepositorio::cabecera);
    }

    public Optional<Cabecera> deSocio(DSLContext dsl, UUID socioId, UUID importacionId) {
        return dsl.fetchOptional(
                        CABECERA + " WHERE id = ?::uuid AND socio_comercial_id = ?::uuid", importacionId, socioId)
                .map(ImportacionesRepositorio::cabecera);
    }

    /** El estado del socio, o vacio si no existe. */
    public Optional<String> estadoDelSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid", socioId)
                .map(r -> r.get(0, String.class));
    }

    /** Codigo → id de las categorias ACTIVAS. */
    public Map<String, UUID> categoriasActivas(DSLContext dsl) {
        Map<String, UUID> salida = new HashMap<>();
        dsl.fetch("SELECT codigo, id FROM publicidad.categoria_comercial WHERE activa")
                .forEach(r -> salida.put(r.get(0, String.class), r.get(1, UUID.class)));
        return salida;
    }

    public void insertar(
            DSLContext dsl,
            Cabecera c,
            String clavePlanilla,
            String claveImagenes,
            List<Fila> filas,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.importacion_catalogo
                    (id, socio_comercial_id, formato, estado, clave_objeto_planilla, clave_objeto_imagenes, filas_total,
                     filas_validas, filas_con_error, cargada_por, clave_idempotencia, creada_en, actualizada_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?, ?::uuid, ?, ?::timestamptz, ?::timestamptz)
                """,
                c.id(),
                c.socioId(),
                c.formato(),
                c.estado(),
                clavePlanilla,
                claveImagenes,
                c.filasTotal(),
                c.filasValidas(),
                c.filasConError(),
                c.cargadaPor(),
                c.clave(),
                ahora,
                ahora);
        for (Fila f : filas) {
            Map<String, String> datos = new LinkedHashMap<>(f.datos());
            if (f.claveImagen() != null) {
                datos.put("_claveImagen", f.claveImagen());
            }
            dsl.execute(
                    """
                    INSERT INTO publicidad.fila_importacion_catalogo
                        (importacion_catalogo_id, numero_fila, datos, errores, estado)
                    VALUES (?::uuid, ?, ?::jsonb, ?::jsonb, ?)
                    """,
                    c.id(),
                    f.numero(),
                    json(datos),
                    f.errores().isEmpty() ? null : json(f.errores()),
                    f.estado());
        }
    }

    /** Una pagina de filas por numero, desde el numero siguiente a {@code despuesDe}. */
    public List<Fila> filas(DSLContext dsl, UUID importacionId, boolean soloConErrores, int despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT numero_fila, estado, datos::text AS datos, errores::text AS errores, publicacion_comercial_id
                          FROM publicidad.fila_importacion_catalogo
                         WHERE importacion_catalogo_id = ?::uuid AND numero_fila > ?
                           AND (NOT ? OR estado = 'CON_ERROR')
                         ORDER BY numero_fila LIMIT ?
                        """,
                        importacionId,
                        despuesDe,
                        soloConErrores,
                        limite)
                .map(ImportacionesRepositorio::fila);
    }

    /** LISTA → CONFIRMADA con la precondicion en la escritura: 1 si esta transaccion gano, 0 si no. */
    public int confirmar(DSLContext dsl, UUID importacionId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.importacion_catalogo
                   SET estado = 'CONFIRMADA', confirmada_por = ?::uuid, confirmada_en = ?::timestamptz,
                       actualizada_en = ?::timestamptz
                 WHERE id = ?::uuid AND estado = 'LISTA'
                   AND EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                                WHERE s.id = importacion_catalogo.socio_comercial_id
                                  AND s.estado IN ('POSTULADO', 'ACTIVO'))
                """,
                quien,
                ahora,
                ahora,
                importacionId);
    }

    public int descartar(DSLContext dsl, UUID importacionId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.importacion_catalogo SET estado = 'DESCARTADA', actualizada_en = ?::timestamptz
                 WHERE id = ?::uuid AND estado IN ('LISTA', 'CON_ERRORES')
                """,
                ahora,
                importacionId);
    }

    /** La pieza (PENDIENTE de moderacion: CU-112) y la publicacion BORRADOR de una fila; marca la fila CREADA. */
    public UUID crearProducto(
            DSLContext dsl,
            UUID importacionId,
            int numeroFila,
            UUID socioId,
            UUID anuncianteId,
            String titulo,
            String texto,
            String claveImagen,
            UUID categoriaId,
            BigDecimal precio,
            int entregaDias,
            Integer stock,
            OffsetDateTime vigenteHasta,
            OffsetDateTime ahora) {
        UUID pieza = UUID.randomUUID();
        UUID publicacion = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.pieza_creativa
                    (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, 'IMAGEN', 'PENDIENTE', ?::timestamptz)
                """,
                pieza,
                anuncianteId,
                titulo,
                texto,
                claveImagen,
                ahora);
        dsl.execute(
                """
                INSERT INTO publicidad.publicacion_comercial
                    (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias,
                     vigente_desde, vigente_hasta, estado, stock_total, creada_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?, 'BOB', ?, ?::timestamptz, ?::timestamptz, 'BORRADOR', ?,
                        ?::timestamptz)
                """,
                publicacion,
                socioId,
                pieza,
                categoriaId,
                precio,
                entregaDias,
                ahora,
                vigenteHasta,
                stock,
                ahora);
        dsl.execute(
                """
                UPDATE publicidad.fila_importacion_catalogo SET estado = 'CREADA', publicacion_comercial_id = ?::uuid
                 WHERE importacion_catalogo_id = ?::uuid AND numero_fila = ? AND estado = 'VALIDA'
                """,
                publicacion,
                importacionId,
                numeroFila);
        return publicacion;
    }

    /** La pieza y la publicacion de una fila VALIDA (las demas no crean nada); vigencia hasta el dia siguiente en La Paz. */
    public void crearDeFila(
            DSLContext dsl,
            UUID importacionId,
            UUID socioId,
            UUID anunciante,
            Map<String, UUID> categorias,
            Fila f,
            OffsetDateTime ahora) {
        if (!"VALIDA".equals(f.estado())) {
            return;
        }
        var d = f.datos();
        String hasta = d.get("vigenteHasta");
        crearProducto(
                dsl,
                importacionId,
                f.numero(),
                socioId,
                anunciante,
                d.get("titulo"),
                d.get("texto"),
                f.claveImagen(),
                categorias.get(d.get("categoria")),
                new BigDecimal(d.get("precio")),
                Integer.parseInt(d.get("entregaEstimadaDias")),
                d.get("stock") == null ? null : Integer.valueOf(d.get("stock")),
                hasta == null ? null : ImportacionDeCatalogo.finDeVigencia(hasta),
                ahora);
    }

    public Optional<String> razonSocial(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT razon_social FROM publicidad.socio_comercial WHERE id = ?::uuid", socioId)
                .map(r -> r.get(0, String.class));
    }

    public Optional<UUID> anuncianteDe(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT id FROM publicidad.anunciante WHERE socio_comercial_id = ?::uuid", socioId)
                .map(r -> r.get(0, UUID.class));
    }

    private static Cabecera cabecera(Record r) {
        return new Cabecera(
                r.get("id", UUID.class),
                r.get("socio_comercial_id", UUID.class),
                r.get("formato", String.class),
                r.get("estado", String.class),
                r.get("filas_total", Integer.class),
                r.get("filas_validas", Integer.class),
                r.get("filas_con_error", Integer.class),
                r.get("clave_idempotencia", String.class),
                r.get("cargada_por", UUID.class),
                r.get("creada_en", OffsetDateTime.class),
                r.get("confirmada_en", OffsetDateTime.class));
    }

    private static Fila fila(Record r) {
        Map<String, String> datos = leer(r.get("datos", String.class), new TypeReference<Map<String, String>>() {});
        String claveImagen = datos.remove("_claveImagen");
        String errores = r.get("errores", String.class);
        List<ErrorDeCelda> lista =
                errores == null ? List.of() : leer(errores, new TypeReference<List<ErrorDeCelda>>() {});
        return new Fila(
                r.get("numero_fila", Integer.class),
                r.get("estado", String.class),
                datos,
                claveImagen,
                lista,
                r.get("publicacion_comercial_id", UUID.class));
    }

    private static String json(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("no se pudo serializar la fila", e);
        }
    }

    private static <T> T leer(String s, TypeReference<T> tipo) {
        try {
            return JSON.readValue(s, tipo);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("fila ilegible en la base", e);
        }
    }
}
