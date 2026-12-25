package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Espera;
import bo.aportaya.nucleofinanciero.dominio.PagoDeReparto.Tipo;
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

/** CU-215 · los pagos que corresponden al terminar un grupo, y lo que el libro dice de ese grupo. */
@Component
public class RepartoRepositorio {

    /** {@code false} si ya estaba anotado: hay uno solo por entrega y uno por retiro (R-BIL-41). */
    public boolean anotar(
            DSLContext dsl,
            UUID grupoId,
            Tipo tipo,
            UUID referenciaId,
            UUID participanteId,
            UUID usuarioId,
            int orden,
            Dinero monto) {
        return dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.reparto_del_cierre
                            (grupo_id, tipo, referencia_id, participante_id, usuario_id, orden, monto, moneda, estado)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDIENTE')
                        ON CONFLICT (tipo, referencia_id) DO NOTHING
                        """,
                        grupoId,
                        tipo.name(),
                        referenciaId,
                        participanteId,
                        usuarioId,
                        orden,
                        monto.monto(),
                        monto.moneda().name())
                == 1;
    }

    private static final String PENDIENTES =
            """
            SELECT * FROM nucleo_financiero.reparto_del_cierre
             WHERE grupo_id = ? AND estado = 'PENDIENTE' ORDER BY orden, id
            """;

    /** Los pendientes de un grupo en el orden en que se pagan, sin tomarlos: para saber que billeteras tomar antes. */
    public List<PagoDeReparto> pendientes(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(PENDIENTES, grupoId).map(RepartoRepositorio::pago);
    }

    /** Los mismos, tomados. Se llama con las billeteras ya tomadas. */
    public List<PagoDeReparto> tomarPendientes(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(PENDIENTES + " FOR UPDATE", grupoId).map(RepartoRepositorio::pago);
    }

    /** Los grupos con algo pendiente, desde el siguiente a ese: la vuelta los recorre todos sin cargarlos juntos. */
    public List<UUID> gruposConPendientes(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT grupo_id FROM nucleo_financiero.reparto_del_cierre
                         WHERE estado = 'PENDIENTE' AND grupo_id > ? ORDER BY grupo_id LIMIT ?
                        """,
                        despuesDe,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    public void pagado(DSLContext dsl, UUID id, UUID transaccionId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.reparto_del_cierre
                   SET estado = 'PAGADO', transaccion_id = ?, pagado_en = ?::timestamptz, motivo_espera = NULL
                 WHERE id = ? AND estado = 'PENDIENTE'
                """,
                transaccionId,
                ahora,
                id);
    }

    public void espera(DSLContext dsl, UUID id, Espera motivo) {
        dsl.execute(
                "UPDATE nucleo_financiero.reparto_del_cierre SET motivo_espera = ? WHERE id = ? AND estado = 'PENDIENTE'",
                motivo.name(),
                id);
    }

    /** Los de una persona, del mas nuevo al mas viejo, desde el siguiente a ese. La politica de fila lo vuelve a exigir. */
    public List<PagoDeReparto> de(DSLContext dsl, UUID usuarioId, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM nucleo_financiero.reparto_del_cierre
                         WHERE usuario_id = ? AND (?::uuid IS NULL OR (creado_en, id) <
                               (SELECT u.creado_en, u.id FROM nucleo_financiero.reparto_del_cierre u WHERE u.id = ?))
                         ORDER BY creado_en DESC, id DESC LIMIT ?
                        """,
                        usuarioId,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(RepartoRepositorio::pago);
    }

    /** Los que no se pudieron pagar, de todos los grupos, del mas viejo al mas nuevo. */
    public List<PagoDeReparto> porRevisar(DSLContext dsl, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM nucleo_financiero.reparto_del_cierre
                         WHERE estado = 'PENDIENTE' AND (?::uuid IS NULL OR (creado_en, id) >
                               (SELECT u.creado_en, u.id FROM nucleo_financiero.reparto_del_cierre u WHERE u.id = ?))
                         ORDER BY creado_en, id LIMIT ?
                        """,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(RepartoRepositorio::pago);
    }

    /**
     * Cuanto salio del grupo por esa entrega, segun su asiento. Vacio si el asiento todavia no llego, o si llego y la billetera
     * del grupo no se movio: en los dos casos su saldo miente y no se puede repartir sobre el.
     */
    public Optional<BigDecimal> entregado(DSLContext dsl, UUID entregaId) {
        return dsl.fetchOptional(
                        """
                        SELECT sum(m.debe) FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                         WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = ? AND a.estado = 'CONFIRMADO'
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r WHERE r.asiento_reversa_id = a.id)
                           AND EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                                        WHERE t.asiento_contable_id = a.id)
                        HAVING count(*) > 0
                        """,
                        entregaId)
                .map(f -> f.get(0, BigDecimal.class));
    }

    /** Lo que esa persona puso en la billetera del grupo por sus cuotas, menos lo que se le reverso o reembolso. */
    public BigDecimal aportado(DSLContext dsl, UUID grupoId, UUID usuarioId, UUID cuentaDelGrupo) {
        return enLaCuentaDelGrupo(
                dsl,
                """
                SELECT t.id FROM nucleo_financiero.transaccion_billetera t
                 WHERE t.grupo_id = ? AND t.tipo = 'APORTE_A_GRUPO' AND t.estado = 'APLICADA' AND t.iniciada_por = ?
                UNION
                SELECT t.id FROM nucleo_financiero.transaccion_billetera t
                  JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id AND m.sentido = 'CREDITO'
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE t.grupo_id = ? AND t.tipo = 'DEVOLUCION' AND t.estado = 'APLICADA' AND c.usuario_id = ?
                   AND t.clave_idempotencia LIKE 'reembolso-ejecutado:%'
                """,
                cuentaDelGrupo,
                grupoId,
                usuarioId,
                grupoId,
                usuarioId);
    }

    /** Los recargos por mora de quien espero: estan en la billetera del grupo y no son de este reparto. */
    public BigDecimal deQuienEspero(DSLContext dsl, UUID grupoId, UUID cuentaDelGrupo) {
        return enLaCuentaDelGrupo(
                dsl,
                """
                SELECT t.id FROM nucleo_financiero.transaccion_billetera t
                 WHERE t.grupo_id = ? AND t.tipo = 'RECARGO_MORA' AND t.estado = 'APLICADA'
                """,
                cuentaDelGrupo,
                grupoId);
    }

    /** El efecto neto de unas transacciones sobre esa cuenta, siguiendo sus reversos (y los reversos de esos reversos). */
    private static BigDecimal enLaCuentaDelGrupo(
            DSLContext dsl, String transacciones, UUID cuentaDelGrupo, Object... parametros) {
        Object[] todos = new Object[parametros.length + 1];
        System.arraycopy(parametros, 0, todos, 0, parametros.length);
        todos[parametros.length] = cuentaDelGrupo;
        return dsl.fetchOne(
                        """
                        WITH RECURSIVE origen AS (%s), efecto AS (
                            SELECT id FROM origen
                            UNION
                            SELECT r.transaccion_reverso_id FROM efecto e
                              JOIN nucleo_financiero.reverso_transaccion r ON r.transaccion_original_id = e.id
                             WHERE r.transaccion_reverso_id IS NOT NULL AND r.estado <> 'RECHAZADO'
                        )
                        SELECT coalesce(sum(CASE m.sentido WHEN 'CREDITO' THEN m.monto ELSE -m.monto END), 0)
                          FROM efecto e JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = e.id
                         WHERE m.cuenta_billetera_id = ?
                        """
                                .formatted(transacciones),
                        todos)
                .get(0, BigDecimal.class);
    }

    private static PagoDeReparto pago(Record f) {
        return new PagoDeReparto(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                Tipo.valueOf(f.get("tipo", String.class)),
                f.get("referencia_id", UUID.class),
                f.get("usuario_id", UUID.class),
                Dinero.de(
                        f.get("monto", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).trim())),
                f.get("estado", String.class),
                Optional.ofNullable(f.get("motivo_espera", String.class)).map(Espera::valueOf),
                f.get("creado_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("pagado_en", OffsetDateTime.class)));
    }
}
