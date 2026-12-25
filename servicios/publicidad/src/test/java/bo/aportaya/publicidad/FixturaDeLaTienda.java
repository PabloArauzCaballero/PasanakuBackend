package bo.aportaya.publicidad;

import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.DSLContext;

/**
 * CU-140 · lo que la tienda necesita en la base: categorias, socios, piezas, publicaciones con categoria, compras
 * entregadas con su operacion de ENTREGA y resenas en cada estado (estas pasan por el disparador R-PUB-10). Todo es
 * SINTETICO (regla 97.6): documentos {@code NIT-TIENDA-}, correos {@code .invalid}. {@link #limpiar()} borra lo creado,
 * de lo mas nuevo a lo mas viejo, para que otras clases del mismo contenedor no vean estas filas.
 */
final class FixturaDeLaTienda {

    private static final AtomicInteger SECUENCIA = new AtomicInteger(5000);

    private final DSLContext dsl;
    private final FixturaDePublicidad base;
    private final Deque<String[]> creadas = new ArrayDeque<>();

    FixturaDeLaTienda(DSLContext dsl, FixturaDePublicidad base) {
        this.dsl = dsl;
        this.base = base;
    }

    /** Una categoria del catalogo interno; si el codigo ya existe se deja como se pide (activa o no). */
    UUID categoria(String codigo, String nombre, int orden, boolean activa) {
        dsl.execute(
                """
                INSERT INTO publicidad.categoria_comercial (codigo, nombre, orden, icono_clave, activa)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (codigo) DO UPDATE SET nombre = EXCLUDED.nombre, orden = EXCLUDED.orden,
                                                   activa = EXCLUDED.activa
                """,
                codigo,
                nombre,
                orden,
                codigo.toLowerCase(),
                activa);
        return dsl.fetchOne("SELECT id FROM publicidad.categoria_comercial WHERE codigo = ?", codigo)
                .get(0, UUID.class);
    }

    /** Un socio con su razon social, logo y descripcion; con contacto y documento para probar que NO salen. */
    UUID socio(String estado, String razonSocial) {
        UUID id = UUID.randomUUID();
        int n = SECUENCIA.incrementAndGet();
        dsl.execute(
                """
                INSERT INTO publicidad.socio_comercial
                    (id, razon_social, numero_documento, logo_url, descripcion, email_contacto, telefono_contacto,
                     estado, creado_en)
                VALUES (?, ?, ?, 'https://cdn.ejemplo.invalid/logo.webp', 'Descripcion sintetica', ?, '+59170000000',
                        ?, now())
                """,
                id,
                razonSocial,
                "NIT-TIENDA-" + n,
                "contacto-" + n + "@ejemplo.invalid",
                estado);
        creadas.push(new String[] {"DELETE FROM publicidad.socio_comercial WHERE id = ?", id.toString()});
        if ("ACTIVO".equals(estado)) {
            base.verificar(id);
            creadas.push(new String[] {
                "DELETE FROM publicidad.expediente_kyb_socio WHERE socio_comercial_id = ?", id.toString()
            });
            creadas.push(new String[] {
                "DELETE FROM publicidad.paquete_asignado_socio WHERE socio_comercial_id = ?", id.toString()
            });
        }
        UUID anunciante = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.anunciante
                    (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en)
                VALUES (?, 'SOCIO_COMERCIAL', ?, 'Aliado de prueba', 'ACTIVO', now())
                """,
                anunciante,
                id);
        creadas.push(new String[] {"DELETE FROM publicidad.anunciante WHERE id = ?", anunciante.toString()});
        return id;
    }

    /** Una pieza APROBADA del anunciante del socio, con titulo y texto propios (lo que se busca). */
    UUID pieza(UUID socioId, String titulo, String texto, String moderacion) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.pieza_creativa
                    (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en)
                VALUES (?, (SELECT id FROM publicidad.anunciante WHERE socio_comercial_id = ? LIMIT 1), ?, ?,
                        'https://cdn.ejemplo.invalid/pieza.webp', 'IMAGEN', ?, now())
                """,
                id,
                socioId,
                titulo,
                texto,
                moderacion);
        creadas.push(new String[] {"DELETE FROM publicidad.pieza_creativa WHERE id = ?", id.toString()});
        return id;
    }

    UUID pieza(UUID socioId, String titulo) {
        return pieza(socioId, titulo, null, "APROBADA");
    }

    /** Una publicacion PUBLICADA, vigente desde {@code desde}, con su categoria (o sin ella). */
    UUID publicacion(
            UUID socioId, UUID piezaId, UUID categoriaId, String precio, int entregaDias, OffsetDateTime desde) {
        return publicacion(socioId, piezaId, categoriaId, precio, entregaDias, desde, null);
    }

    UUID publicacion(
            UUID socioId,
            UUID piezaId,
            UUID categoriaId,
            String precio,
            int entregaDias,
            OffsetDateTime desde,
            OffsetDateTime hasta) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.publicacion_comercial
                    (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias,
                     vigente_desde, vigente_hasta, estado)
                VALUES (?, ?, ?, ?, ?::numeric, 'BOB', ?, ?::timestamptz, ?::timestamptz, 'PUBLICADA')
                """,
                id,
                socioId,
                piezaId,
                categoriaId,
                precio,
                entregaDias,
                desde,
                hasta);
        creadas.push(new String[] {"DELETE FROM publicidad.publicacion_comercial WHERE id = ?", id.toString()});
        return id;
    }

    /** Una compra en {@code estado}; con {@code hastaLaEntrega}, tambien su operacion de ENTREGA ese tiempo despues. */
    UUID compra(UUID publicacionId, String estado, OffsetDateTime creada, Duration hastaLaEntrega) {
        UUID id = UUID.randomUUID();
        UUID socio = dsl.fetchOne(
                        "SELECT socio_comercial_id FROM publicidad.publicacion_comercial WHERE id = ?", publicacionId)
                .get(0, UUID.class);
        dsl.execute(
                """
                INSERT INTO publicidad.compra_a_aliado
                    (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id,
                     monto, moneda, estado, clave_idempotencia, creada_en, actualizada_en)
                VALUES (?, ?, ?, ?, gen_random_uuid(), gen_random_uuid(), 10.00, 'BOB', ?, ?, ?::timestamptz, now())
                """,
                id,
                publicacionId,
                socio,
                base.usuario(),
                estado,
                "tienda-" + id,
                creada);
        creadas.push(new String[] {"DELETE FROM publicidad.compra_a_aliado WHERE id = ?", id.toString()});
        creadas.push(new String[] {
            "DELETE FROM publicidad.compra_a_aliado_operacion WHERE compra_a_aliado_id = ?", id.toString()
        });
        creadas.push(new String[] {"DELETE FROM publicidad.resena_compra WHERE compra_a_aliado_id = ?", id.toString()});
        if (hastaLaEntrega != null) {
            dsl.execute(
                    """
                    INSERT INTO publicidad.compra_a_aliado_operacion (compra_a_aliado_id, tipo, clave_idempotencia, creada_en)
                    VALUES (?, 'ENTREGA', ?, ?::timestamptz)
                    """,
                    id,
                    "entrega-" + id,
                    creada.plus(hastaLaEntrega));
        }
        return id;
    }

    /** Una resena de la compra (entregada) con sus estrellas y su estado de moderacion. */
    void resena(UUID compraId, int estrellasProducto, int estrellasSocio, String estadoModeracion) {
        dsl.execute(
                """
                INSERT INTO publicidad.resena_compra
                    (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por,
                     estrellas_producto, estrellas_socio, texto, estado_moderacion, clave_idempotencia,
                     actualizada_en)
                SELECT c.id, c.publicacion_comercial_id, c.socio_comercial_id, c.comprada_por, ?, ?,
                       'Resena sintetica', ?, ?, now()
                  FROM publicidad.compra_a_aliado c WHERE c.id = ?
                """,
                estrellasProducto,
                estrellasSocio,
                estadoModeracion,
                "resena-" + compraId,
                compraId);
    }

    /** Compra PAGADA con su entrega a la hora y una resena PUBLICADA: lo minimo para que una oferta tenga estrellas. */
    void calificada(UUID publicacionId, int estrellasProducto, OffsetDateTime creada) {
        resena(compra(publicacionId, "PAGADA", creada, Duration.ofHours(1)), estrellasProducto, 5, "PUBLICADA");
    }

    /** Borra lo creado con su DELETE fijo, de lo mas nuevo a lo mas viejo (resenas y operaciones antes que la compra). */
    void limpiar() {
        while (!creadas.isEmpty()) {
            String[] fila = creadas.pop();
            dsl.execute(fila[0], UUID.fromString(fila[1]));
        }
    }

    /** Arma la consulta de CU-140 de a un filtro, para que cada caso diga solo lo que cambia. */
    static final class Pedido {
        private String latitud, longitud, q, categoria;
        private Integer radioKm;
        private UUID socio;
        private String precioMin, precioMax;
        private String orden = "RECIENTES";
        private String cursor;
        private OffsetDateTime fecha;
        private UUID id;
        private Integer entrega, calificacion;
        private int limite = 20;

        Pedido q(String valor) {
            q = valor;
            return this;
        }

        Pedido categoria(String valor) {
            categoria = valor;
            return this;
        }

        Pedido socio(UUID valor) {
            socio = valor;
            return this;
        }

        Pedido precios(String min, String max) {
            precioMin = min;
            precioMax = max;
            return this;
        }

        Pedido orden(String valor) {
            orden = valor;
            return this;
        }

        Pedido cursor(String valor) {
            cursor = valor;
            return this;
        }

        Pedido despues(OffsetDateTime f, UUID i) {
            fecha = f;
            id = i;
            return this;
        }

        Pedido entrega(Integer valor) {
            entrega = valor;
            return this;
        }

        Pedido calificacion(Integer valor) {
            calificacion = valor;
            return this;
        }

        Pedido desde(String lat, String lon, Integer km) {
            latitud = lat;
            longitud = lon;
            radioKm = km;
            return this;
        }

        Pedido limite(int valor) {
            limite = valor;
            return this;
        }

        Consulta armar() {
            return new Consulta(
                    Optional.ofNullable(q),
                    Optional.ofNullable(categoria),
                    Optional.ofNullable(socio),
                    Optional.ofNullable(precioMin),
                    Optional.ofNullable(precioMax),
                    Optional.ofNullable(entrega),
                    Optional.ofNullable(calificacion),
                    Optional.ofNullable(orden),
                    Optional.ofNullable(cursor),
                    Optional.ofNullable(fecha),
                    Optional.ofNullable(id),
                    Optional.ofNullable(latitud),
                    Optional.ofNullable(longitud),
                    Optional.ofNullable(radioKm),
                    limite);
        }
    }
}
