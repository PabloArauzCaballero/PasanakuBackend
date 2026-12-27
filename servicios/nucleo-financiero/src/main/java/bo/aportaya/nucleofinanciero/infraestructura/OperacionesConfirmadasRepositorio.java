package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.OperacionDelLibro;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Las transacciones aplicadas del libro con su titular, para que {@code cumplimiento} las lea por contrato (regla 98.1.1).
 *
 * <p>El titular es la persona de la cuenta debitada y, si esa cuenta no es de una persona (la custodia en una recarga), la
 * de la acreditada. Sin ninguna persona queda vacio: es operativa propia o de una empresa.
 */
@Component
public class OperacionesConfirmadasRepositorio {

    private static final String CAMPOS =
            """
            SELECT t.id, t.secuencia, t.tipo, t.monto_total, t.moneda, t.ocurrida_en,
                   (SELECT c.usuario_id
                      FROM nucleo_financiero.movimiento_billetera m
                      JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                     WHERE m.transaccion_id = t.id AND c.usuario_id IS NOT NULL
                     ORDER BY (m.sentido = 'DEBITO') DESC, m.orden
                     LIMIT 1) AS titular_id
              FROM nucleo_financiero.transaccion_billetera t
             WHERE t.estado = 'APLICADA'
            """;

    static final String DE_LA_PERSONA =
            """
            WITH suyas AS MATERIALIZED (
              SELECT DISTINCT m.transaccion_id
                FROM nucleo_financiero.cuenta_billetera c
                JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = c.id
               WHERE c.usuario_id = ?
            ), en_ventana AS MATERIALIZED (
              SELECT t.id, t.secuencia, t.tipo, t.monto_total, t.moneda, t.ocurrida_en, t.estado
                FROM suyas s
                JOIN nucleo_financiero.transaccion_billetera t ON t.id = s.transaccion_id
               WHERE t.ocurrida_en >= ?::timestamptz AND t.secuencia > ?
            )
            """
                    + CAMPOS.replace("nucleo_financiero.transaccion_billetera t", "en_ventana t")
                    + " ORDER BY t.secuencia LIMIT ?";

    public Optional<OperacionDelLibro> ver(DSLContext dsl, UUID transaccionId) {
        return dsl.fetchOptional(CAMPOS + " AND t.id = ?", transaccionId)
                .map(OperacionesConfirmadasRepositorio::operacion);
    }

    /** Las que siguen a {@code despuesDe} en el orden del libro. */
    public List<OperacionDelLibro> despuesDe(DSLContext dsl, long despuesDe, int limite) {
        return dsl.fetch(CAMPOS + " AND t.secuencia > ? ORDER BY t.secuencia LIMIT ?", despuesDe, limite)
                .map(OperacionesConfirmadasRepositorio::operacion);
    }

    /**
     * Las de una persona desde ese instante, en el orden del libro: su ventana completa. Parte de sus movimientos y no de
     * las operaciones de la plataforma; {@code MATERIALIZED} fija ese orden, elija lo que elija el planificador.
     */
    public List<OperacionDelLibro> deLaPersona(
            DSLContext dsl, UUID titularId, OffsetDateTime desde, long despuesDe, int limite) {
        return dsl.fetch(DE_LA_PERSONA, titularId, desde, despuesDe, limite)
                .map(OperacionesConfirmadasRepositorio::operacion);
    }

    private static OperacionDelLibro operacion(Record f) {
        return new OperacionDelLibro(
                f.get("id", UUID.class),
                f.get("secuencia", Long.class),
                f.get("tipo", String.class),
                Optional.ofNullable(f.get("titular_id", UUID.class)),
                Dinero.de(
                        f.get("monto_total", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).trim())),
                f.get("ocurrida_en", OffsetDateTime.class));
    }
}
