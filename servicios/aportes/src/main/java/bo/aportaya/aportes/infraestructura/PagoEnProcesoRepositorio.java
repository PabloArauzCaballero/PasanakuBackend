package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Los pagos con saldo que esperan el debito de {@code nucleo-financiero}. Nacen {@code EN_PROCESO} y salen de ahi una sola
 * vez, con una fila de historial (R-BIL-30, append-only): {@code uq_historial_estado_pago_salida} decide la carrera.
 */
@Component
public class PagoEnProcesoRepositorio {

    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String ACREDITADO = "ACREDITADO";
    public static final String RECHAZADO = "RECHAZADO";

    private static final String SIGUE_EN_PROCESO =
            """
            q.estado = 'EN_PROCESO'
              AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago hq WHERE hq.pago_id = q.id)
            """;

    /** Para una consulta sobre {@code obligacion_aporte o}: la cuota no tiene un pago esperando el debito. */
    static final String SIN_PAGO_EN_PROCESO =
            " AND NOT EXISTS (SELECT 1 FROM aportes.pago q WHERE q.obligacion_id = o.id AND " + SIGUE_EN_PROCESO + ") ";

    /**
     * Para leer {@code obligacion_aporte}: va en la MISMA consulta que el estado de la cuota. En dos consultas, el debito podia
     * confirmarse en el medio y mostrar «pendiente y sin pago en proceso» de una cuota recien pagada.
     */
    static final Field<Boolean> TIENE_UN_PAGO_EN_PROCESO = DSL.field(
                    """
                    EXISTS (SELECT 1 FROM aportes.pago q WHERE q.obligacion_id = obligacion_aporte.id AND
                    """
                            + SIGUE_EN_PROCESO + ")",
                    Boolean.class)
            .as("pago_en_proceso");

    public boolean hayEn(DSLContext dsl, UUID obligacionId) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM aportes.pago q WHERE q.obligacion_id = ? AND
                        """
                                + SIGUE_EN_PROCESO,
                        obligacionId)
                .isEmpty();
    }

    /** Lo que esa persona ya mando a pagar con su saldo y todavia no se debito. */
    public Dinero comprometidoPor(DSLContext dsl, UUID usuarioId, Moneda moneda) {
        var total = dsl.fetchOne(
                        """
                        SELECT COALESCE(SUM(q.monto), 0) FROM aportes.pago q WHERE q.registrado_por = ? AND q.moneda = ? AND
                        """
                                + SIGUE_EN_PROCESO,
                        usuarioId,
                        moneda.name())
                .get(0, BigDecimal.class);
        return Dinero.de(total, moneda);
    }

    /** Cuando pago la persona: es la fecha que cuenta para la puntualidad, no la del debito. */
    public Optional<OffsetDateTime> pagadoEn(DSLContext dsl, UUID pagoId) {
        return dsl.fetchOptional("SELECT fecha_hora_pago FROM aportes.pago WHERE id = ?", pagoId)
                .map(f -> f.get(0, OffsetDateTime.class));
    }

    /** {@code false} si ya habia salido de {@code EN_PROCESO}: la precondicion va en la escritura. */
    public boolean resolver(DSLContext dsl, UUID pagoId, String estadoNuevo, String motivo) {
        return dsl.execute(
                        """
                        INSERT INTO aportes.historial_estado_pago
                            (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                        SELECT gen_random_uuid(), q.id, 'EN_PROCESO', ?, ?, clock_timestamp()
                          FROM aportes.pago q
                         WHERE q.id = ? AND
                        """
                                + SIGUE_EN_PROCESO
                                + " ON CONFLICT (pago_id, estado_anterior) DO NOTHING",
                        estadoNuevo,
                        motivo,
                        pagoId)
                == 1;
    }

    /** Cuantos esperan el debito desde antes de {@code limite}: deberian ser cero. */
    public int esperandoDesdeAntesDe(DSLContext dsl, OffsetDateTime limite) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM aportes.pago q WHERE q.fecha_hora_pago < ?::timestamptz AND
                        """
                                + SIGUE_EN_PROCESO,
                        limite)
                .get(0, Integer.class);
    }

    /** ¿Ese pago lo hizo esta persona? */
    public boolean loRegistro(DSLContext dsl, UUID obligacionId, String clave, UUID usuarioId) {
        String suyo =
                "SELECT 1 FROM aportes.pago WHERE obligacion_id = ? AND clave_idempotencia = ? AND registrado_por = ?";
        return dsl.fetchOptional(suyo, obligacionId, clave, usuarioId).isPresent();
    }
}
