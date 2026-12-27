package bo.aportaya.grupos.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que {@code grupos} sabe de un grupo que termino y hace falta para repartir lo que quedo (CU-215). */
@Component
public class RepartoDelGrupoRepositorio {

    /** {@code bolsa}: lo que recibe un turno cuando aportan todos, una cuota por cada periodo del grupo. */
    public record Terminado(UUID grupoId, BigDecimal bolsa, String moneda) {}

    public record TurnoCobrado(UUID turnoId, int numero, UUID entregaId, UUID participanteId, UUID usuarioId) {}

    /** {@code maximo}: lo que se calculo al irse, neto de lo que debia. */
    public record Retirado(
            UUID solicitudId,
            UUID participanteId,
            UUID usuarioId,
            BigDecimal maximo,
            java.util.Optional<BigDecimal> deuda) {}

    /** Un turno cobrado antes de que se guardara de que entrega fue: no hay con que comparar la bolsa. */
    private static final String SIN_DATO_DE_ENTREGA =
            """
            EXISTS (SELECT 1 FROM grupos.turno t WHERE t.grupo_id = g.id AND t.estado = 'COBRADO'
                       AND (t.entrega_id IS NULL OR t.cobrado_por IS NULL))
            """;

    /**
     * Una entrega que el banco devolvio y no se hace de nuevo: el turno quedo sin dueño (quien lo cobro se habia retirado antes de
     * cobrar, y lo suyo es lo que aporto).
     */
    private static final String SIN_NUEVA_ENTREGA =
            "t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL AND t.entrega_id IS NOT NULL AND %s IS NULL AND NOT %s"
                    .formatted(TurnoRepositorio.DUENO, TurnoRepositorio.SIN_SABER_DE_QUIEN);

    /** Un turno devuelto que nadie puede cobrar ni repartir: no se sabe si quien lo cobro ya habia cobrado cuando se fue. ALR-72
     * mira lo mismo ({@code fn_ops_devueltas_sin_saber_de_quien}). */
    private static final String NO_SE_SABE_DE_QUIEN =
            "EXISTS (SELECT 1 FROM grupos.turno t WHERE t.grupo_id = g.id AND %s IS NULL AND %s)"
                    .formatted(TurnoRepositorio.DUENO, TurnoRepositorio.SIN_SABER_DE_QUIEN);

    /** Terminados con alguien que se fue a los que les falta ese dato: no se reparten solos, los tiene que ver una persona. */
    public int sinDatoDeEntrega(DSLContext dsl) {
        return dsl.fetchOne(
                        """
                        SELECT count(*) FROM grupos.grupo g WHERE g.estado = 'FINALIZADO' AND %s
                           AND EXISTS (SELECT 1 FROM grupos.participante p WHERE p.grupo_id = g.id AND p.estado = 'RETIRADO')
                        """
                                .formatted(SIN_DATO_DE_ENTREGA))
                .get(0, Integer.class);
    }

    /** Grupos, terminados o no, que esperan que una persona diga si quien se retiro ya habia cobrado. */
    public int sinSaberDeQuien(DSLContext dsl) {
        return dsl.fetchOne("SELECT count(*) FROM grupos.grupo g WHERE %s".formatted(NO_SE_SABE_DE_QUIEN))
                .get(0, Integer.class);
    }

    /**
     * Los grupos {@code FINALIZADO} de los que nunca salio el aviso, tambien los que terminaron antes de que existiera, y los que
     * ya avisaron y despues tuvieron una entrega devuelta que no se hace de nuevo. Tomados: otra replica sigue con los que quedan.
     * {@code reemitirDesde}: un aviso con {@code sinNuevaEntrega} anterior a ese momento cuenta como no enviado.
     */
    public List<Terminado> sinAvisar(DSLContext dsl, String tipoDeEvento, OffsetDateTime reemitirDesde, int limite) {
        return dsl.fetch(
                        """
                        SELECT g.id, g.monto_aporte * g.num_periodos AS bolsa, g.moneda FROM grupos.grupo g
                         WHERE g.estado = 'FINALIZADO'
                           AND (NOT EXISTS (SELECT 1 FROM grupos.evento_dominio e
                                             WHERE e.agregado_id = g.id AND e.tipo = ?)
                             OR EXISTS (SELECT 1 FROM grupos.turno t WHERE t.grupo_id = g.id AND %s
                                           AND NOT EXISTS (SELECT 1 FROM grupos.evento_dominio e
                                                            WHERE e.agregado_id = g.id AND e.tipo = ?
                                                              AND e.ocurrido_en >= ?::timestamptz
                                                              AND e.payload -> 'sinNuevaEntrega' @> to_jsonb(t.entrega_id::text))))
                           AND NOT %s AND NOT %s
                         ORDER BY g.id
                         LIMIT ?
                         FOR UPDATE OF g SKIP LOCKED
                        """
                                .formatted(SIN_NUEVA_ENTREGA, SIN_DATO_DE_ENTREGA, NO_SE_SABE_DE_QUIEN),
                        tipoDeEvento,
                        tipoDeEvento,
                        reemitirDesde,
                        limite)
                .map(f -> new Terminado(
                        f.get("id", UUID.class),
                        f.get("bolsa", BigDecimal.class),
                        f.get("moneda", String.class).trim()));
    }

    /** Las entregas devueltas que no se hacen de nuevo: su plata queda para el reparto. */
    public List<UUID> sinNuevaEntrega(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        "SELECT t.entrega_id FROM grupos.turno t WHERE t.grupo_id = ? AND %s ORDER BY t.orden_asignado"
                                .formatted(SIN_NUEVA_ENTREGA),
                        grupoId)
                .map(f -> f.get(0, UUID.class));
    }

    /**
     * Los que se cobraron, con su entrega y con quien lo cobro. Tambien los que el banco devolvio y se pagan de nuevo: a su dueño
     * le corresponde la bolsa completa igual.
     */
    public List<TurnoCobrado> cobrados(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT t.id, t.orden_asignado, t.entrega_id, p.id AS participante, p.usuario_id
                          FROM grupos.turno t
                          JOIN grupos.participante p ON p.id = CASE t.estado WHEN 'COBRADO' THEN t.cobrado_por ELSE %s END
                         WHERE t.grupo_id = ? AND t.entrega_id IS NOT NULL
                           AND (t.estado = 'COBRADO' OR t.devuelto_en IS NOT NULL)
                         ORDER BY t.orden_asignado
                        """
                                .formatted(TurnoRepositorio.DUENO),
                        grupoId)
                .map(f -> new TurnoCobrado(
                        f.get("id", UUID.class),
                        f.get("orden_asignado", Integer.class),
                        f.get("entrega_id", UUID.class),
                        f.get("participante", UUID.class),
                        f.get("usuario_id", UUID.class)));
    }

    /**
     * Quienes se fueron sin haber cobrado (ni tienen por cobrar de nuevo un pago devuelto), en el orden en que se fueron. Tambien
     * quien no tenia nada a favor en ese momento: una cuota suya pudo debitarse despues, y eso lo sabe el libro.
     */
    public List<Retirado> retirados(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT s.id, s.participante_id, p.usuario_id, s.liquidacion_calculada, s.deuda_al_irse
                          FROM grupos.solicitud_retiro s JOIN grupos.participante p ON p.id = s.participante_id
                         WHERE p.grupo_id = ? AND s.posicion IN ('ACREEDORA', 'NEUTRA')
                           AND s.estado IN ('PENDIENTE', 'APROBADA') AND p.estado = 'RETIRADO'
                           AND NOT EXISTS (SELECT 1 FROM grupos.turno t
                                            WHERE t.cobrado_por = p.id AND (t.estado = 'COBRADO' OR %s = p.id))
                         ORDER BY s.solicitado_en, s.id
                        """
                                .formatted(TurnoRepositorio.DUENO),
                        grupoId)
                .map(f -> new Retirado(
                        f.get("id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("liquidacion_calculada", BigDecimal.class),
                        java.util.Optional.ofNullable(f.get("deuda_al_irse", BigDecimal.class))));
    }
}
