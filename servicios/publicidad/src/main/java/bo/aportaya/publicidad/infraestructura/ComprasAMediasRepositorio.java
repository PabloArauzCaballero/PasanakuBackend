package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.CompraTrabada;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio.Compra;
import java.math.BigDecimal;
import java.time.Duration;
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
     * nunca supieron si su saldo se aparto (recien desde {@code sinSaber}), y las cerradas sin cargo que hay que volver a mirar. Primero la que hace mas que espera.
     */
    public List<Compra> aMedias(
            DSLContext dsl, OffsetDateTime ahora, OffsetDateTime quietasDesde, OffsetDateTime sinSaber, int tope) {
        return dsl.fetch(
                        """
                        SELECT * FROM publicidad.compra_a_aliado
                         WHERE (estado = 'ENTREGA_CONFIRMADA'
                                OR (estado = 'PAGO_FALLIDO' AND motivo_cierre = 'RECHAZADA')
                                OR (estado = 'RETENIDA' AND cancelacion_pedida_en IS NOT NULL)
                                OR (estado = 'RECHAZADA' AND proximo_intento_en IS NOT NULL
                                    AND (motivo_cierre = 'SIN_RESPUESTA' OR retencion_id IS NOT NULL))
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
     * antes de cierto momento, una compra sin respuesta con demasiados intentos, o una cerrada con su saldo sin devolver. La alarma las cuenta y Operaciones las
     * lista desde aca: no pueden discrepar.
     */
    private static final String TRABADAS =
            """
            WITH trabada AS (
                SELECT c.id, c.socio_comercial_id, c.intentos_de_cierre, c.ultimo_error, c.proximo_intento_en,
                       CASE WHEN c.estado = 'RECHAZADA' AND c.retencion_id IS NULL THEN 'SABER_SI_SE_APARTO'
                            WHEN c.estado IN ('RETENIDA', 'RECHAZADA') THEN 'DEVOLVER_AL_CLIENTE'
                            WHEN c.estado = 'PENDIENTE_RETENCION' THEN 'SABER_SI_SE_APARTO'
                            ELSE 'PAGAR_AL_NEGOCIO' END AS paso,
                       CASE c.estado WHEN 'RETENIDA' THEN c.cancelacion_pedida_en
                                     WHEN 'PENDIENTE_RETENCION' THEN c.creada_en
                                     ELSE COALESCE(c.entregada_en, c.actualizada_en) END AS desde,
                       NOT (c.estado = 'PAGO_FALLIDO' AND c.motivo_cierre IS DISTINCT FROM 'RECHAZADA') AS se_reintenta
                  FROM publicidad.compra_a_aliado c
                 WHERE c.estado = 'PAGO_FALLIDO'
                    OR (c.estado = 'ENTREGA_CONFIRMADA' AND COALESCE(c.entregada_en, c.actualizada_en) <= ?::timestamptz)
                    OR (c.estado = 'RETENIDA' AND c.cancelacion_pedida_en <= ?::timestamptz)
                    OR (c.estado = 'PENDIENTE_RETENCION' AND c.intentos_de_cierre >= ?)
                    OR (c.estado = 'RECHAZADA' AND c.proximo_intento_en IS NOT NULL
                        AND ((c.retencion_id IS NOT NULL AND c.actualizada_en <= ?::timestamptz)
                             OR (c.motivo_cierre = 'SIN_RESPUESTA' AND c.intentos_de_cierre >= ?))))
            """;

    private static final String CUANTAS = TRABADAS + "SELECT count(*)::int FROM trabada";

    private static final String CUALES = TRABADAS
            + """
            SELECT t.*, s.razon_social FROM trabada t
              JOIN publicidad.socio_comercial s ON s.id = t.socio_comercial_id
             WHERE (?::timestamptz IS NULL OR (t.desde, t.id) > (?::timestamptz, ?::uuid))
             ORDER BY t.desde, t.id LIMIT ?
            """;

    public int trabadas(DSLContext dsl, int intentos, OffsetDateTime hasta) {
        return dsl.fetchOne(CUANTAS, hasta, hasta, intentos, hasta, intentos).get(0, Integer.class);
    }

    /** De la que lleva mas tiempo a la que menos. Sin nada de quien compro. */
    public List<CompraTrabada> cuales(
            DSLContext dsl, int intentos, OffsetDateTime hasta, Optional<CompraTrabada.Desde> despuesDe, int limite) {
        var marca = despuesDe.map(CompraTrabada.Desde::marca).orElse(null);
        return dsl.fetch(
                        CUALES,
                        hasta,
                        hasta,
                        intentos,
                        hasta,
                        intentos,
                        marca,
                        marca,
                        despuesDe.map(CompraTrabada.Desde::id).orElse(null),
                        limite)
                .map(f -> new CompraTrabada(
                        f.get("id", UUID.class),
                        f.get("socio_comercial_id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("paso", String.class),
                        f.get("desde", OffsetDateTime.class),
                        Optional.ofNullable(f.get("intentos_de_cierre", Integer.class))
                                .orElse(0),
                        Optional.ofNullable(f.get("ultimo_error", String.class)),
                        f.get("se_reintenta", Boolean.class)
                                ? Optional.ofNullable(f.get("proximo_intento_en", OffsetDateTime.class))
                                : Optional.empty(),
                        f.get("se_reintenta", Boolean.class)));
    }

    /** Con que codigo fallo la ultima vez; nunca un mensaje. */
    public boolean anotarError(DSLContext dsl, UUID compraId, String codigo) {
        return dsl.execute(
                        "UPDATE publicidad.compra_a_aliado SET ultimo_error = ? WHERE id = ?::uuid", codigo, compraId)
                == 1;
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

    /** Una compra ya cerrada tiene saldo apartado: se anota cual, una vez, para devolverlo. */
    public boolean saldoPorDevolver(
            DSLContext dsl, UUID compraId, UUID retencionId, OffsetDateTime proximo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET retencion_id = ?::uuid, intentos_de_cierre = 0, proximo_intento_en = ?::timestamptz,
                               actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RECHAZADA' AND retencion_id IS NULL
                        """,
                        retencionId,
                        proximo,
                        ahora,
                        compraId)
                == 1;
    }

    /** No aparecio nada: se mira una vez mas al cumplirse {@code ultima} desde el cierre; si ya paso, no se mira mas. */
    public boolean revisarPorUltimaVez(DSLContext dsl, UUID compraId, OffsetDateTime ahora, Duration ultima) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET intentos_de_cierre = 0, proximo_intento_en =
                               CASE WHEN ?::timestamptz < actualizada_en + ?::interval THEN actualizada_en + ?::interval END
                         WHERE id = ?::uuid AND estado = 'RECHAZADA' AND retencion_id IS NULL
                        """,
                        ahora,
                        ultima.toString(),
                        ultima.toString(),
                        compraId)
                == 1;
    }

    /** La que se rechazo solo por falta de confirmacion vuelve a empezar: el plazo corre desde ahora y compra lo que se ve ahora. */
    public boolean reabrir(DSLContext dsl, UUID compraId, UUID piezaId, BigDecimal precio, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET estado = 'PENDIENTE_RETENCION', motivo_cierre = NULL, pieza_creativa_id = ?::uuid,
                               monto = ?::numeric,
                               creada_en = ?::timestamptz, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RECHAZADA' AND motivo_cierre = 'SIN_CONFIRMACION'
                        """,
                        piezaId,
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
    public Optional<Reverso> pagoRevertido(DSLContext dsl, UUID retencionId, OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET pago_revertido_en = COALESCE(pago_revertido_en, ?::timestamptz), actualizada_en = ?::timestamptz
                         WHERE retencion_id = ?::uuid RETURNING id, pago_revertido_en = ?::timestamptz AS primero
                        """,
                        ahora,
                        ahora,
                        retencionId,
                        ahora))
                .map(f -> new Reverso(f.get("id", UUID.class), f.get("primero", Boolean.class)));
    }

    /** {@code primero}: falso si esa compra ya se sabia revertida. */
    public record Reverso(UUID compraId, boolean primero) {}

    /** Si el reverso de su pago ya se conoce. */
    public boolean estaRevertida(DSLContext dsl, UUID compraId) {
        return !dsl.fetch(
                        "SELECT 1 FROM publicidad.compra_a_aliado WHERE id = ?::uuid AND pago_revertido_en IS NOT NULL",
                        compraId)
                .isEmpty();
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
