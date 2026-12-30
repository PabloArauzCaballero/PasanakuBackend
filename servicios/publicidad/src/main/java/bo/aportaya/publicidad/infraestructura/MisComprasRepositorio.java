package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.ImagenDeLaTienda;
import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * «Mis compras» (MKT Ola 1, CU-141, H1.S4.M6): las compras de quien tiene la sesion y nada mas. El filtro por
 * {@code comprada_por} va en la consulta (BOLA a nivel de lista), de la mas nueva a la mas vieja con desempate por id
 * para que la paginacion no repita ni pierda filas. Del socio se lee la razon social y el logo publicos, nunca su
 * documento ni su contacto; el titulo y la imagen son los de la compra, no los de ahora; de la compra, nunca la billetera ni la retencion (respuesta minima, regla 90.1.8).
 */
@Component
public class MisComprasRepositorio {

    private static final String DE_LA_PERSONA =
            """
            SELECT c.id, c.publicacion_comercial_id, c.socio_comercial_id, s.razon_social, s.logo_url, pc.titulo,
                   pc.id AS pieza_id, CASE WHEN pc.tipo_recurso = 'IMAGEN' AND pc.estado_moderacion = 'APROBADA'
                                           THEN pc.url_recurso END AS recurso,
                   c.monto, c.moneda, c.estado, c.creada_en, r.id AS resena_id, c.expira_en, c.entregada_en,
                   c.sucursal_socio_id, c.pago_revertido_en, cat.codigo AS categoria_codigo,
                   c.reclamo_id, c.reclamo_abierto_en, c.reclamo_responder_hasta, c.reclamo_decision,
                   c.reclamo_terminado_en, c.reclamo_respondido_en
              FROM publicidad.compra_a_aliado c
              JOIN publicidad.socio_comercial s ON s.id = c.socio_comercial_id
              JOIN publicidad.publicacion_comercial p ON p.id = c.publicacion_comercial_id
              JOIN publicidad.pieza_creativa pc ON pc.id = coalesce(c.pieza_creativa_id, p.pieza_creativa_id)
              LEFT JOIN publicidad.categoria_comercial cat ON cat.id = p.categoria_id
              LEFT JOIN publicidad.resena_compra r ON r.compra_a_aliado_id = c.id
             WHERE c.comprada_por = ?::uuid
               AND (?::timestamptz IS NULL OR (c.creada_en, c.id) < (?::timestamptz, ?::uuid))
             ORDER BY c.creada_en DESC, c.id DESC LIMIT ?
            """;

    public List<MiCompra> pagina(
            DSLContext dsl, UUID persona, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int n) {
        // Sentencia completa y fija (prohibicion 2): el cursor es opcional por bind, nunca concatenado.
        OffsetDateTime fecha = antesDeId.isPresent() ? antesDe.orElse(null) : null;
        UUID desdeId = fecha == null ? null : antesDeId.get();
        return dsl.fetch(DE_LA_PERSONA, persona, fecha, fecha, desdeId, n).map(MisComprasRepositorio::compra);
    }

    private static MiCompra compra(Record f) {
        return new MiCompra(
                f.get("id", UUID.class),
                f.get("publicacion_comercial_id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("razon_social", String.class),
                Optional.ofNullable(f.get("logo_url", String.class)),
                f.get("titulo", String.class),
                Optional.ofNullable(
                        ImagenDeLaTienda.url(f.get("pieza_id", UUID.class), f.get("recurso", String.class))),
                f.get("monto", BigDecimal.class),
                f.get("moneda", String.class).trim(),
                f.get("estado", String.class),
                f.get("creada_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("resena_id", UUID.class)),
                Optional.ofNullable(f.get("expira_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("entregada_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("sucursal_socio_id", UUID.class)),
                Optional.ofNullable(f.get("pago_revertido_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("categoria_codigo", String.class)),
                reclamo(f));
    }

    /** Recien cuando nucleo congelo (hay plazo) el reclamo existe para quien compro. */
    private static Optional<ReclamoDeCompra> reclamo(Record f) {
        return Optional.ofNullable(f.get("reclamo_responder_hasta", OffsetDateTime.class))
                .map(vence -> ReclamoDeCompra.de(
                        f.get("reclamo_id", UUID.class),
                        f.get("reclamo_abierto_en", OffsetDateTime.class),
                        vence,
                        Optional.ofNullable(f.get("reclamo_decision", String.class)),
                        Optional.ofNullable(f.get("reclamo_terminado_en", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("reclamo_respondido_en", OffsetDateTime.class))));
    }

    public record MiCompra(
            UUID id,
            UUID publicacionId,
            UUID socioId,
            String nombreDelSocio,
            Optional<String> logoDelSocio,
            String titulo,
            Optional<String> imagenUrl,
            BigDecimal monto,
            String moneda,
            String estado,
            OffsetDateTime creadaEn,
            Optional<UUID> resenaId,
            Optional<OffsetDateTime> venceEn,
            Optional<OffsetDateTime> entregadaEn,
            Optional<UUID> sucursalId,
            Optional<OffsetDateTime> pagoRevertidoEn,
            Optional<String> categoriaCodigo,
            Optional<ReclamoDeCompra> reclamo) {}
}
