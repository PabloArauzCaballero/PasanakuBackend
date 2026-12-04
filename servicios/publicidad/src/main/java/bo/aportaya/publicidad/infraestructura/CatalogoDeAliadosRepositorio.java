package bo.aportaya.publicidad.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * El catalogo de aliados (CORR-C H4): solo lectura de lo que esta a la venta.
 *
 * <p>A la venta = publicacion PUBLICADA y vigente, de un socio ACTIVO, con su pieza APROBADA
 * (R-PUB-04) y subida por un anunciante ACTIVO de ESE mismo socio: un socio no puede vender con
 * la pieza de otro. No se lee el documento ni el contacto del socio: lo que no se lee no se puede
 * filtrar por error a la respuesta. El nombre que se devuelve es la razon social del socio verificado
 * (CU-110), no un nombre comercial: la boveda no modela ese dato todavia (REV-C R-C-11).
 */
@Component
public class CatalogoDeAliadosRepositorio {

    private static final String A_LA_VENTA =
            """
            SELECT p.id, p.socio_comercial_id, s.razon_social, c.titulo, c.texto,
                   CASE WHEN c.tipo_recurso = 'IMAGEN' THEN c.url_recurso END AS imagen_url,
                   p.precio, p.moneda, p.entrega_estimada_dias, p.vigente_desde, p.vigente_hasta
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.socio_comercial s
                ON s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'
              JOIN publicidad.pieza_creativa c
                ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a
                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO'
               AND a.socio_comercial_id = p.socio_comercial_id
             WHERE p.estado = 'PUBLICADA'
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)""";

    /** Pagina del catalogo, de la mas nueva a la mas vieja (vigente_desde, id), R-PUB-07. */
    public List<Publicacion> pagina(
            DSLContext dsl,
            OffsetDateTime ahora,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite) {
        var parametros = new ArrayList<Object>(List.of(ahora, ahora));
        String cursor = "";
        if (antesDe.isPresent() && antesDeId.isPresent()) {
            cursor = " AND (p.vigente_desde, p.id) < (?::timestamptz, ?::uuid)";
            parametros.add(antesDe.get());
            parametros.add(antesDeId.get());
        }
        parametros.add(limite);
        return dsl.fetch(
                        A_LA_VENTA + cursor + " ORDER BY p.vigente_desde DESC, p.id DESC LIMIT ?", parametros.toArray())
                .map(CatalogoDeAliadosRepositorio::publicacion);
    }

    /** Una publicacion, solo si esta a la venta ahora. */
    public Optional<Publicacion> una(DSLContext dsl, UUID publicacionId, OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(A_LA_VENTA + " AND p.id = ?::uuid", ahora, ahora, publicacionId))
                .map(CatalogoDeAliadosRepositorio::publicacion);
    }

    private static Publicacion publicacion(Record f) {
        return new Publicacion(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("razon_social", String.class),
                f.get("titulo", String.class),
                f.get("texto", String.class),
                f.get("imagen_url", String.class),
                f.get("precio", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("entrega_estimada_dias", Integer.class),
                f.get("vigente_desde", OffsetDateTime.class),
                f.get("vigente_hasta", OffsetDateTime.class));
    }

    public record Publicacion(
            UUID id,
            UUID socioId,
            String nombreDelSocio,
            String titulo,
            String texto,
            String imagenUrl,
            BigDecimal precio,
            String moneda,
            int entregaEstimadaDias,
            OffsetDateTime vigenteDesde,
            OffsetDateTime vigenteHasta) {}
}
