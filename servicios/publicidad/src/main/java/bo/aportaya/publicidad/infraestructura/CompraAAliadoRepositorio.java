package bo.aportaya.publicidad.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code compra_a_aliado}, su stock y sus operaciones (CU-139, CORR-C H5, R-PUB-08).
 *
 * <p>Cada cambio de estado es un {@code UPDATE ... WHERE estado = <el esperado>}: la precondicion va en la escritura, no
 * en un SELECT previo (regla 96.3.2). Dos procesos que intentan cerrar la misma compra (el aliado confirma, la retencion
 * vence) se resuelven en la base: uno actualiza una fila, el otro cero. El stock se devuelve en la MISMA sentencia que
 * cierra la compra, asi que repetir el cierre no lo devuelve dos veces.
 */
@Component
public class CompraAAliadoRepositorio {

    /** La oferta tal como se puede comprar ahora: a la venta (mismas condiciones que el catalogo) y con su stock. */
    private static final String A_LA_VENTA =
            """
            SELECT p.id, p.pieza_creativa_id, p.socio_comercial_id, p.precio, p.moneda, p.entrega_estimada_dias,
                   p.stock_total, p.stock_reservado
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.socio_comercial s ON s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'
               AND publicidad.socio_verificado(s.id)
              JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id AND a.estado = 'ACTIVO'
               AND a.socio_comercial_id = p.socio_comercial_id
             WHERE p.estado = 'PUBLICADA'
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)
               AND p.id = ?::uuid""";

    public Optional<Oferta> ofertaALaVenta(DSLContext dsl, UUID publicacionId, OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(A_LA_VENTA, ahora, ahora, publicacionId))
                .map(f -> new Oferta(
                        f.get("id", UUID.class),
                        f.get("pieza_creativa_id", UUID.class),
                        f.get("socio_comercial_id", UUID.class),
                        f.get("precio", BigDecimal.class),
                        f.get("moneda", String.class).trim(),
                        f.get("entrega_estimada_dias", Integer.class)));
    }

    /** Reserva una unidad; falso si no queda (NULL = sin tope). La condicion esta en el UPDATE. */
    public boolean reservarUna(DSLContext dsl, UUID publicacionId) {
        return dsl.execute(
                        """
                        UPDATE publicidad.publicacion_comercial
                           SET stock_reservado = stock_reservado + 1
                         WHERE id = ?::uuid AND (stock_total IS NULL OR stock_reservado < stock_total)
                        """,
                        publicacionId)
                == 1;
    }

    public Optional<Compra> porClave(DSLContext dsl, String clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave))
                .map(CompraAAliadoRepositorio::compra);
    }

    public Optional<Compra> ver(DSLContext dsl, UUID compraId) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM publicidad.compra_a_aliado WHERE id = ?::uuid", compraId))
                .map(CompraAAliadoRepositorio::compra);
    }

    /** La compra con su fila bloqueada hasta el fin de la transaccion: serializa confirmar, emitir y contar intentos. */
    public Optional<Compra> bloqueada(DSLContext dsl, UUID compraId) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT * FROM publicidad.compra_a_aliado WHERE id = ?::uuid FOR UPDATE", compraId))
                .map(CompraAAliadoRepositorio::compra);
    }

    /** RETENIDA → ENTREGA_CONFIRMADA con quien y cuando; la base exige ademas el codigo usado (R-PUB-21). */
    public boolean confirmarEntrega(DSLContext dsl, UUID compraId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET estado = 'ENTREGA_CONFIRMADA', entregada_en = ?::timestamptz, entregada_por = ?::uuid,
                               actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RETENIDA' AND cancelacion_pedida_en IS NULL
                        """,
                        ahora,
                        quien,
                        ahora,
                        compraId)
                == 1;
    }

    /**
     * La compra nace PENDIENTE_RETENCION; la UNIQUE de la clave es la ultima barrera contra el doble envio. Guarda la pieza que
     * se compro: el producto despues puede corregirse y apuntar a otra (CU-147).
     */
    public void registrar(DSLContext dsl, Compra c, UUID piezaId) {
        dsl.execute(
                """
                INSERT INTO publicidad.compra_a_aliado
                    (id, publicacion_comercial_id, pieza_creativa_id, socio_comercial_id, comprada_por, cuenta_billetera_id, monto,
                     moneda, estado, clave_idempotencia, creada_en, actualizada_en, sucursal_socio_id)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::numeric, ?, 'PENDIENTE_RETENCION', ?,
                        ?::timestamptz, ?::timestamptz, ?::uuid)
                """,
                c.id(),
                c.publicacionId(),
                piezaId,
                c.socioId(),
                c.compradaPor(),
                c.cuentaBilleteraId(),
                c.monto(),
                c.moneda(),
                c.claveIdempotencia(),
                c.creadaEn(),
                c.creadaEn(),
                c.sucursalId().orElse(null));
    }

    /** PENDIENTE_RETENCION → RETENIDA, con la retencion y su vencimiento. */
    public boolean retenida(
            DSLContext dsl, UUID compraId, UUID retencionId, OffsetDateTime expiraEn, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET estado = 'RETENIDA', retencion_id = ?::uuid, expira_en = ?::timestamptz, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'PENDIENTE_RETENCION'
                        """,
                        retencionId,
                        expiraEn,
                        ahora,
                        compraId)
                == 1;
    }

    /**
     * Cierra la compra pasando de {@code desde} a {@code hacia} y, si {@code devolverStock}, devuelve la unidad en la
     * MISMA sentencia: si la compra ya no estaba en {@code desde}, ni el estado ni el stock cambian.
     */
    public boolean cerrar(
            DSLContext dsl,
            UUID compraId,
            List<String> desde,
            String hacia,
            Optional<String> motivo,
            boolean devolverStock,
            OffsetDateTime ahora) {
        // Los estados viajan como parametro (lista blanca abajo), nunca pegados al SQL (prohibicion 2).
        String[] estados =
                desde.stream().map(CompraAAliadoRepositorio::soloLetras).toArray(String[]::new);
        if (!devolverStock) {
            return dsl.execute(
                            """
                            UPDATE publicidad.compra_a_aliado
                               SET estado = ?, motivo_cierre = COALESCE(?::varchar, motivo_cierre),
                                   actualizada_en = ?::timestamptz
                             WHERE id = ?::uuid AND estado = ANY (?::varchar[])
                            """,
                            hacia,
                            motivo.orElse(null),
                            ahora,
                            compraId,
                            estados)
                    == 1;
        }
        return dsl.execute(
                        """
                        WITH cerrada AS (
                            UPDATE publicidad.compra_a_aliado
                               SET estado = ?, motivo_cierre = COALESCE(?::varchar, motivo_cierre),
                                   actualizada_en = ?::timestamptz
                             WHERE id = ?::uuid AND estado = ANY (?::varchar[])
                         RETURNING publicacion_comercial_id)
                        UPDATE publicidad.publicacion_comercial p
                           SET stock_reservado = p.stock_reservado - 1
                          FROM cerrada
                         WHERE p.id = cerrada.publicacion_comercial_id
                        """,
                        hacia,
                        motivo.orElse(null),
                        ahora,
                        compraId,
                        estados)
                == 1;
    }

    /** ENTREGA_CONFIRMADA → PAGADA con la transaccion del libro. */
    public boolean pagada(DSLContext dsl, UUID compraId, UUID transaccionId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET estado = 'PAGADA', transaccion_pago_id = ?::uuid, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado IN ('ENTREGA_CONFIRMADA', 'PAGO_FALLIDO')
                        """,
                        transaccionId,
                        ahora,
                        compraId)
                == 1;
    }

    /** Si ese usuario representa (ACTIVO) a ese socio, con cualquier rol. No alcanza para confirmar una entrega (CU-167). */
    public boolean representa(DSLContext dsl, UUID usuarioId, UUID socioId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial
                                        WHERE usuario_id = ?::uuid AND socio_comercial_id = ?::uuid
                                          AND estado = 'ACTIVO')
                        """,
                        usuarioId,
                        socioId)
                .get(0, Boolean.class);
    }

    /** Registra la clave de una confirmacion o cancelacion; la UNIQUE decide entre dos iguales. */
    public Optional<Operacion> operacion(DSLContext dsl, String clave) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT compra_a_aliado_id, tipo FROM publicidad.compra_a_aliado_operacion
                         WHERE clave_idempotencia = ?
                        """,
                        clave))
                .map(f -> new Operacion(f.get("compra_a_aliado_id", UUID.class), f.get("tipo", String.class)));
    }

    public boolean registrarOperacion(DSLContext dsl, UUID compraId, String tipo, String clave, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO publicidad.compra_a_aliado_operacion
                            (id, compra_a_aliado_id, tipo, clave_idempotencia, creada_en)
                        VALUES (gen_random_uuid(), ?::uuid, ?, ?, ?::timestamptz)
                        ON CONFLICT (clave_idempotencia) DO NOTHING
                        """,
                        compraId,
                        tipo,
                        clave,
                        ahora)
                == 1;
    }

    private static String soloLetras(String estado) {
        if (!estado.matches("[A-Z_]+")) {
            throw new IllegalArgumentException("estado invalido");
        }
        return estado;
    }

    static Compra compra(Record f) {
        return new Compra(
                f.get("id", UUID.class),
                f.get("publicacion_comercial_id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("comprada_por", UUID.class),
                f.get("cuenta_billetera_id", UUID.class),
                Optional.ofNullable(f.get("retencion_id", UUID.class)),
                f.get("monto", BigDecimal.class),
                f.get("moneda", String.class).trim(),
                f.get("estado", String.class),
                f.get("clave_idempotencia", String.class),
                Optional.ofNullable(f.get("expira_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("transaccion_pago_id", UUID.class)),
                f.get("creada_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("sucursal_socio_id", UUID.class)),
                Optional.ofNullable(f.get("motivo_cierre", String.class)),
                Optional.ofNullable(f.get("cancelacion_pedida_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("intentos_de_cierre", Integer.class)).orElse(0));
    }

    public record Oferta(
            UUID id, UUID piezaId, UUID socioId, BigDecimal precio, String moneda, int entregaEstimadaDias) {}

    public record Operacion(UUID compraId, String tipo) {}

    public record Compra(
            UUID id,
            UUID publicacionId,
            UUID socioId,
            UUID compradaPor,
            UUID cuentaBilleteraId,
            Optional<UUID> retencionId,
            BigDecimal monto,
            String moneda,
            String estado,
            String claveIdempotencia,
            Optional<OffsetDateTime> expiraEn,
            Optional<UUID> transaccionPagoId,
            OffsetDateTime creadaEn,
            Optional<UUID> sucursalId,
            Optional<String> motivoCierre,
            Optional<OffsetDateTime> cancelacionPedidaEn,
            int intentosDeCierre) {}
}
