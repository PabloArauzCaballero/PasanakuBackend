package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las compras que esperan un paso mas (CU-139, R-PUB-08): cual toca, cuanto espera y la cancelacion pedida. */
public final class ComprasAMediasRepositorio {

    /**
     * Las que quedaron a medias y ya les toca: entregas confirmadas sin pagar (con las
     * {@code PAGO_FALLIDO} de antes de separar una falla pasajera de un rechazo: se prueban de nuevo), cancelaciones pedidas sin liberar y las que
     * nunca supieron si su saldo se aparto (recien desde {@code sinSaber}). Primero la que hace mas que espera.
     */
    public List<Compra> aMedias(
            DSLContext dsl, OffsetDateTime ahora, OffsetDateTime quietasDesde, OffsetDateTime sinSaber, int tope) {
        return dsl.fetch(
                        """
                        SELECT * FROM publicidad.compra_a_aliado
                         WHERE (estado = 'ENTREGA_CONFIRMADA'
                                OR (estado = 'PAGO_FALLIDO' AND motivo_cierre = 'RECHAZADA')
                                OR (estado = 'RETENIDA' AND cancelacion_pedida_en IS NOT NULL)
                                OR (estado = 'PENDIENTE_RETENCION' AND creada_en < ?::timestamptz))
                           AND (proximo_intento_en <= ?::timestamptz
                                OR (proximo_intento_en IS NULL AND actualizada_en <= ?::timestamptz))
                         ORDER BY COALESCE(proximo_intento_en, actualizada_en), id LIMIT ?
                        """,
                        sinSaber,
                        ahora,
                        quietasDesde,
                        tope)
                .map(CompraAAliadoRepositorio::compra);
    }

    /**
     * Las que alguien tiene que mirar: un pago rechazado por regla, una entrega sin pagar o una cancelacion sin devolver desde
     * antes de {@code desde}, o una compra sin respuesta con demasiados intentos.
     */
    public int trabadas(DSLContext dsl, int intentos, OffsetDateTime desde) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM publicidad.compra_a_aliado
                         WHERE estado = 'PAGO_FALLIDO'
                            OR (estado = 'ENTREGA_CONFIRMADA' AND COALESCE(entregada_en, actualizada_en) <= ?::timestamptz)
                            OR (estado = 'RETENIDA' AND cancelacion_pedida_en <= ?::timestamptz)
                            OR (estado = 'PENDIENTE_RETENCION' AND intentos_de_cierre >= ?)
                        """,
                        desde,
                        desde,
                        intentos)
                .get(0, Integer.class);
    }

    public boolean postergar(DSLContext dsl, UUID compraId, int fallidos, OffsetDateTime proximo) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET intentos_de_cierre = ?, proximo_intento_en = ?::timestamptz
                         WHERE id = ?::uuid
                        """,
                        fallidos,
                        proximo,
                        compraId)
                == 1;
    }

    /** La que se rechazo solo por falta de confirmacion vuelve a empezar; el plazo corre desde ahora. */
    public boolean reabrir(DSLContext dsl, UUID compraId, BigDecimal precio, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET estado = 'PENDIENTE_RETENCION', motivo_cierre = NULL, monto = ?::numeric,
                               creada_en = ?::timestamptz, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RECHAZADA' AND motivo_cierre = 'SIN_CONFIRMACION'
                        """,
                        precio,
                        ahora,
                        ahora,
                        compraId)
                == 1;
    }

    /** Su saldo llego tarde y se devuelve: esta compra ya no puede confirmarse, hay que empezar otra. */
    public boolean noReabrir(DSLContext dsl, UUID compraId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET motivo_cierre = 'CONFIRMACION_INVALIDA', actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RECHAZADA' AND motivo_cierre = 'SIN_CONFIRMACION'
                        """,
                        ahora,
                        compraId)
                == 1;
    }

    /**
     * Anota que el pago de la compra de esa retencion se reverso. No exige {@code PAGADA}: publicidad puede enterarse del
     * pago despues que del reverso. Ni el estado ni el stock cambian: el producto se entrego. Repetirlo conserva la primera.
     */
    public Optional<UUID> pagoRevertido(DSLContext dsl, UUID retencionId, OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET pago_revertido_en = COALESCE(pago_revertido_en, ?::timestamptz), actualizada_en = ?::timestamptz
                         WHERE retencion_id = ?::uuid RETURNING id
                        """,
                        ahora,
                        ahora,
                        retencionId))
                .map(f -> f.get("id", UUID.class));
    }

    /** Deja escrito que quien compro la cancelo: desde aca la entrega no se confirma. Repetirlo conserva el primero. */
    public boolean pedirCancelacion(DSLContext dsl, UUID compraId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET cancelacion_pedida_en = COALESCE(cancelacion_pedida_en, ?::timestamptz),
                               actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RETENIDA'
                        """,
                        ahora,
                        ahora,
                        compraId)
                == 1;
    }

    /** Nucleo no dejo liberar: la compra sigue como estaba y se puede entregar. */
    public boolean retirarCancelacion(DSLContext dsl, UUID compraId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET cancelacion_pedida_en = NULL, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RETENIDA'
                        """,
                        ahora,
                        compraId)
                == 1;
    }
}
