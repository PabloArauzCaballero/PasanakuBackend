package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code resena_compra} y {@code denuncia_resena} (MKT Ola 1, CU-141, R-PUB-10).
 *
 * <p>La elegibilidad va EN LA ESCRITURA (regla 96.3.2): la resena se inserta con un {@code INSERT ... SELECT} desde la
 * compra filtrada por id, comprador y estado entregado, y producto y socio se copian de la compra. Si la compra no
 * califica, se insertan cero filas; el trigger de R-PUB-10 lo vuelve a exigir por si alguien escribe sin pasar por
 * aca. La UNIQUE por compra y la de la clave deciden entre dos envios simultaneos ({@code ON CONFLICT DO NOTHING}:
 * el segundo no inserta, no revienta). Responder es un {@code UPDATE} con la precondicion adentro; denunciar no
 * cambia el estado de la resena (A11, contrato 1.4.0).
 *
 * <p>Las sentencias por las que se lista y se agrega salen de una lista blanca ({@link Ambito}), enteras y fijas.
 */
@Component
public class ResenaDeCompraRepositorio {

    public Optional<Resena> porClave(DSLContext dsl, String clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.resena_compra WHERE clave_idempotencia = ?", clave))
                .map(ResenaDeCompraRepositorio::resena);
    }

    /** La resena cuya respuesta se escribio con esa clave (1.4.0, {@code clave_respuesta} unica). */
    public Optional<Resena> porClaveDeRespuesta(DSLContext dsl, String clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.resena_compra WHERE clave_respuesta = ?", clave))
                .map(ResenaDeCompraRepositorio::resena);
    }

    public Optional<Resena> ver(DSLContext dsl, UUID resenaId) {
        return Optional.ofNullable(dsl.fetchOne("SELECT * FROM publicidad.resena_compra WHERE id = ?::uuid", resenaId))
                .map(ResenaDeCompraRepositorio::resena);
    }

    public Optional<Resena> porCompra(DSLContext dsl, UUID compraId) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT * FROM publicidad.resena_compra WHERE compra_a_aliado_id = ?::uuid", compraId))
                .map(ResenaDeCompraRepositorio::resena);
    }

    /**
     * Inserta la resena PUBLICADA solo si la compra es de {@code actor} y esta entregada. Devuelve falso si no se
     * inserto nada (no califica, ya tiene resena o la clave ya se uso): quien llama averigua cual.
     */
    public boolean insertarSiCalifica(DSLContext dsl, NuevaResena n) {
        return dsl.execute(
                        """
                        INSERT INTO publicidad.resena_compra
                            (id, compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por,
                             estrellas_producto, estrellas_socio, texto, texto_filtrado, estado_moderacion,
                             clave_idempotencia, creada_en, actualizada_en)
                        SELECT ?::uuid, c.id, c.publicacion_comercial_id, c.socio_comercial_id, c.comprada_por,
                               ?, ?, ?, ?, 'PUBLICADA', ?, ?::timestamptz, ?::timestamptz
                          FROM publicidad.compra_a_aliado c
                         WHERE c.id = ?::uuid AND c.comprada_por = ?::uuid
                           AND c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')
                        ON CONFLICT DO NOTHING
                        """,
                        n.id(),
                        n.estrellasProducto(),
                        n.estrellasSocio(),
                        n.texto(),
                        n.textoFiltrado(),
                        n.clave(),
                        n.ahora(),
                        n.ahora(),
                        n.compraId(),
                        n.actor())
                == 1;
    }

    /** La unica respuesta del socio, con su clave: solo si todavia no tiene (la base ademas no deja editarla). */
    public boolean responder(
            DSLContext dsl, UUID resenaId, String texto, UUID representante, String clave, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.resena_compra
                           SET respuesta_socio = ?, respondida_por = ?::uuid, respondida_en = ?::timestamptz,
                               clave_respuesta = ?, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND respuesta_socio IS NULL
                        """,
                        texto,
                        representante,
                        ahora,
                        clave,
                        ahora,
                        resenaId)
                == 1;
    }

    /** La denuncia que se registro con esa clave (1.4.0, {@code clave_idempotencia} unica). */
    public Optional<Denuncia> denunciaPorClave(DSLContext dsl, String clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.denuncia_resena WHERE clave_idempotencia = ?", clave))
                .map(ResenaDeCompraRepositorio::denuncia);
    }

    public Optional<Denuncia> denunciaDe(DSLContext dsl, UUID resenaId, UUID denunciante) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT * FROM publicidad.denuncia_resena WHERE resena_compra_id = ?::uuid AND denunciada_por = ?::uuid",
                        resenaId,
                        denunciante))
                .map(ResenaDeCompraRepositorio::denuncia);
    }

    /**
     * La denuncia ABIERTA con su clave; las UNIQUE (resena, denunciante) y de la clave deciden entre dos envios: el
     * segundo no inserta. La resena NO cambia de estado (A11): sigue PUBLICADA hasta que moderacion resuelve.
     */
    public boolean denunciar(DSLContext dsl, Denuncia d, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO publicidad.denuncia_resena
                            (id, resena_compra_id, denunciada_por, motivo, detalle, estado, clave_idempotencia, creada_en)
                        VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, 'ABIERTA', ?, ?::timestamptz)
                        ON CONFLICT DO NOTHING
                        """,
                        d.id(),
                        d.resenaId(),
                        d.denunciadaPor(),
                        d.motivo(),
                        d.detalle(),
                        d.clave(),
                        ahora)
                == 1;
    }

    /** Las PUBLICADAS del ambito, de la mas nueva a la mas vieja con desempate por id. */
    public List<Resena> publicadas(
            DSLContext dsl, Ambito ambito, UUID id, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int n) {
        OffsetDateTime fecha = antesDeId.isPresent() ? antesDe.orElse(null) : null;
        UUID desdeId = fecha == null ? null : antesDeId.get();
        return dsl.fetch(ambito.pagina, id, fecha, fecha, desdeId, n).map(ResenaDeCompraRepositorio::resena);
    }

    /** El agregado de estrellas del ambito contando SOLO las PUBLICADAS (las en revision u ocultas no suman). */
    public CalificacionAgregada agregado(DSLContext dsl, Ambito ambito, UUID id) {
        Record f = dsl.fetchOne(ambito.agregado, id);
        return new CalificacionAgregada(
                f.get("uno", Long.class),
                f.get("dos", Long.class),
                f.get("tres", Long.class),
                f.get("cuatro", Long.class),
                f.get("cinco", Long.class));
    }

    /**
     * Lista blanca de por donde se lista y que estrellas se agregan: la publicacion (producto) o el socio. Cada
     * ambito trae sus sentencias COMPLETAS y fijas (prohibicion 2: nada se arma concatenando, ni siquiera constantes).
     * El cursor es opcional por bind: con fecha nula la condicion no filtra.
     */
    public enum Ambito {
        PUBLICACION(
                """
                SELECT * FROM publicidad.resena_compra
                 WHERE estado_moderacion = 'PUBLICADA' AND publicacion_comercial_id = ?::uuid
                   AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
                 ORDER BY creada_en DESC, id DESC LIMIT ?
                """,
                """
                SELECT count(*) FILTER (WHERE estrellas_producto = 1) AS uno,
                       count(*) FILTER (WHERE estrellas_producto = 2) AS dos,
                       count(*) FILTER (WHERE estrellas_producto = 3) AS tres,
                       count(*) FILTER (WHERE estrellas_producto = 4) AS cuatro,
                       count(*) FILTER (WHERE estrellas_producto = 5) AS cinco
                  FROM publicidad.resena_compra
                 WHERE estado_moderacion = 'PUBLICADA' AND publicacion_comercial_id = ?::uuid
                """),
        SOCIO(
                """
                SELECT * FROM publicidad.resena_compra
                 WHERE estado_moderacion = 'PUBLICADA' AND socio_comercial_id = ?::uuid
                   AND (?::timestamptz IS NULL OR (creada_en, id) < (?::timestamptz, ?::uuid))
                 ORDER BY creada_en DESC, id DESC LIMIT ?
                """,
                """
                SELECT count(*) FILTER (WHERE estrellas_socio = 1) AS uno,
                       count(*) FILTER (WHERE estrellas_socio = 2) AS dos,
                       count(*) FILTER (WHERE estrellas_socio = 3) AS tres,
                       count(*) FILTER (WHERE estrellas_socio = 4) AS cuatro,
                       count(*) FILTER (WHERE estrellas_socio = 5) AS cinco
                  FROM publicidad.resena_compra
                 WHERE estado_moderacion = 'PUBLICADA' AND socio_comercial_id = ?::uuid
                """);

        private final String pagina;
        private final String agregado;

        Ambito(String pagina, String agregado) {
            this.pagina = pagina;
            this.agregado = agregado;
        }
    }

    private static Resena resena(Record f) {
        return new Resena(
                f.get("id", UUID.class),
                f.get("compra_a_aliado_id", UUID.class),
                f.get("publicacion_comercial_id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("escrita_por", UUID.class),
                f.get("estrellas_producto", Integer.class),
                f.get("estrellas_socio", Integer.class),
                Optional.ofNullable(f.get("texto", String.class)),
                f.get("texto_filtrado", Boolean.class),
                f.get("estado_moderacion", String.class),
                Optional.ofNullable(f.get("respuesta_socio", String.class)),
                Optional.ofNullable(f.get("respondida_por", UUID.class)),
                Optional.ofNullable(f.get("respondida_en", OffsetDateTime.class)),
                f.get("clave_idempotencia", String.class),
                Optional.ofNullable(f.get("clave_respuesta", String.class)),
                f.get("creada_en", OffsetDateTime.class));
    }

    private static Denuncia denuncia(Record f) {
        return new Denuncia(
                f.get("id", UUID.class),
                f.get("resena_compra_id", UUID.class),
                f.get("denunciada_por", UUID.class),
                f.get("motivo", String.class),
                f.get("detalle", String.class),
                f.get("estado", String.class),
                f.get("clave_idempotencia", String.class));
    }

    /** Lo que se inserta. {@code texto} ya viene filtrado; nunca el original. */
    public record NuevaResena(
            UUID id,
            UUID compraId,
            UUID actor,
            int estrellasProducto,
            int estrellasSocio,
            String texto,
            boolean textoFiltrado,
            String clave,
            OffsetDateTime ahora) {}

    public record Resena(
            UUID id,
            UUID compraId,
            UUID publicacionId,
            UUID socioId,
            UUID escritaPor,
            int estrellasProducto,
            int estrellasSocio,
            Optional<String> texto,
            boolean textoFiltrado,
            String estado,
            Optional<String> respuestaSocio,
            Optional<UUID> respondidaPor,
            Optional<OffsetDateTime> respondidaEn,
            String clave,
            Optional<String> claveRespuesta,
            OffsetDateTime creadaEn) {}

    public record Denuncia(
            UUID id, UUID resenaId, UUID denunciadaPor, String motivo, String detalle, String estado, String clave) {}
}
