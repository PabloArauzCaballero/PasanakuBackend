package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.TURNO;

import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Lo que le pasa a un turno y a su periodo al final: se cobra, se liquida, o cierra sin que nadie lo cobre. */
@Component
public class TurnoRepositorio {

    /** En {@code evento_consumido}, con el id del participante: esa persona ya cobro un turno del grupo. */
    public static final String MARCA_DE_COBRO = "grupos.turno-entregado.cobro";

    /**
     * Quien es HOY el dueño de un turno: el titular de su cupo, si sigue vinculado al grupo. {@code empty} = el turno no existe;
     * adentro, vacio = existe y no tiene dueño.
     */
    public Optional<Optional<UUID>> titularDelTurno(DSLContext dsl, UUID turnoId) {
        return dsl.select(PARTICIPANTE.ID, DSL.field(DE_QUIEN_YA_CUMPLIO, UUID.class))
                .from(TURNO.as("t"))
                .join(CUPO)
                .on(CUPO.ID.eq(TURNO.as("t").CUPO_ID))
                .leftJoin(PARTICIPANTE)
                .on(PARTICIPANTE.ID.eq(CUPO.PARTICIPANTE_ID))
                .and(PARTICIPANTE.ESTADO.in(
                        EstadoDeParticipante.VINCULADOS.stream().map(Enum::name).toList()))
                .where(TURNO.as("t").ID.eq(turnoId))
                .fetchOptional(f -> Optional.ofNullable(f.value1()).or(() -> Optional.ofNullable(f.value2())));
    }

    /**
     * Un pago devuelto de alguien que se retiro DESPUES de cobrar: el turno sigue siendo suyo. Quien se fue antes de cobrar no,
     * aunque la cuenta le haya quedado en cero: a ese se le devuelve lo que aporto.
     */
    private static final String DE_QUIEN_YA_CUMPLIO =
            """
            (SELECT s.participante_id FROM grupos.solicitud_retiro s
              WHERE t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL
                AND s.participante_id = t.cobrado_por AND s.ya_habia_cobrado)
            """;

    /** SQL: el banco devolvio el pago del turno {@code t} a alguien que se retiro y no se sabe si ya habia cobrado. No se supone. */
    static final String SIN_SABER_DE_QUIEN =
            """
            (t.estado <> 'COBRADO' AND t.devuelto_en IS NOT NULL AND EXISTS (
                SELECT 1 FROM grupos.solicitud_retiro s
                 WHERE s.participante_id = t.cobrado_por AND s.ya_habia_cobrado IS NULL))
            """;

    /** SQL: el turno {@code t} tiene a quien entregarse, con la misma regla que {@link #titularDelTurno}: de quien es, o NULL. */
    static final String DUENO =
            """
            coalesce((SELECT d.id FROM grupos.cupo dc JOIN grupos.participante d ON d.id = dc.participante_id
                       WHERE dc.id = t.cupo_id AND d.estado IN (%s)), %s)
            """
                    .formatted(
                            EstadoDeParticipante.VINCULADOS.stream()
                                    .map(e -> "'" + e.name() + "'")
                                    .sorted()
                                    .collect(java.util.stream.Collectors.joining(", ")),
                            DE_QUIEN_YA_CUMPLIO);

    /**
     * SQL: esa persona cobro su turno. La marca queda aunque el banco devuelva el pago; deja de valer cuando el turno que cobro
     * ya no figura cobrado. Sin {@code cobrado_por} (cobros de antes de guardarlo) vale la marca sola. Un solo parametro: la marca.
     */
    static final String YA_COBRO =
            """
            (EXISTS (SELECT 1 FROM grupos.evento_consumido c WHERE c.consumidor = ? AND c.id_evento = p.id)
             AND NOT EXISTS (SELECT 1 FROM grupos.turno tc WHERE tc.cobrado_por = p.id AND tc.estado <> 'COBRADO'))
            """;

    /**
     * Completa si ya habia cobrado al irse quien figura cobrando ese turno, en los retiros que no lo guardaron. Va ANTES de cambiar
     * el turno: la entrega nueva pisa {@code confirmado_en}. {@code ACREEDORA} es siempre que no: asi la calculo el retiro. Las
     * demas salen de cuando se entrego algun turno suyo y de cuando se anoto aca que cobro; si no coinciden, queda sin dato.
     */
    public void completarSiYaHabiaCobrado(DSLContext dsl, UUID turnoId) {
        dsl.execute(
                """
                UPDATE grupos.solicitud_retiro s SET ya_habia_cobrado = CASE
                         WHEN s.posicion = 'ACREEDORA' THEN false
                         WHEN h.entregado <= s.solicitado_en AND h.anotado <= s.solicitado_en THEN true
                         WHEN h.entregado > s.solicitado_en AND h.anotado > s.solicitado_en THEN false
                       END
                  FROM (SELECT t.cobrado_por,
                               (SELECT min(o.confirmado_en) FROM grupos.turno o WHERE o.cobrado_por = t.cobrado_por) AS entregado,
                               (SELECT c.consumido_en FROM grupos.evento_consumido c
                                 WHERE c.id_evento = t.cobrado_por AND c.consumidor = ?) AS anotado
                          FROM grupos.turno t WHERE t.id = ?) h
                 WHERE s.participante_id = h.cobrado_por AND s.ya_habia_cobrado IS NULL
                """,
                MARCA_DE_COBRO,
                turnoId);
    }

    /** El estado del turno, bloqueado, solo si es de ESE periodo y ESE grupo. */
    public Optional<String> bloquear(DSLContext dsl, UUID turnoId, UUID periodoId, UUID grupoId) {
        return dsl.fetchOptional(
                        "SELECT estado FROM grupos.turno WHERE id = ? AND periodo_id = ? AND grupo_id = ? FOR UPDATE",
                        turnoId,
                        periodoId,
                        grupoId)
                .map(f -> f.get(0, String.class));
    }

    /**
     * Marca el turno cobrado por esa persona. Falso si el banco ya devolvio ESA entrega: los avisos van por temas distintos y la
     * devolucion puede llegar primero. {@code confirmado_en} guarda la ultima entrega: asi una devolucion vieja no la deshace.
     * Guarda tambien con que entrega se cobro: el reparto del cierre (CU-215) mira en el libro cuanto salio por ella.
     */
    public boolean cobrar(
            DSLContext dsl, UUID turnoId, UUID entregaId, UUID participanteId, OffsetDateTime entregadoEn) {
        return dsl.execute(
                        """
                        UPDATE grupos.turno
                           SET estado = 'COBRADO', entrega_id = ?, cobrado_por = ?,
                               confirmado_en = GREATEST(confirmado_en, ?::timestamptz)
                         WHERE id = ? AND (devuelto_en IS NULL OR devuelto_en < ?::timestamptz)
                        """,
                        entregaId,
                        participanteId,
                        entregadoEn,
                        turnoId,
                        entregadoEn)
                == 1;
    }

    /**
     * Anota que el banco devolvio el pago, y de que entrega era: puede llegar antes que el cobro. Cierto si el turno figuraba
     * cobrado por esa entrega y vuelve a estar pendiente.
     */
    public boolean devolver(DSLContext dsl, UUID turnoId, UUID entregaId, OffsetDateTime devueltoEn) {
        dsl.execute(
                """
                UPDATE grupos.turno SET devuelto_en = GREATEST(devuelto_en, ?::timestamptz), entrega_id = coalesce(entrega_id, ?)
                 WHERE id = ?
                """,
                devueltoEn,
                entregaId,
                turnoId);
        return dsl.execute(
                        """
                        UPDATE grupos.turno SET estado = 'PROGRAMADO'
                         WHERE id = ? AND estado = 'COBRADO' AND (confirmado_en IS NULL OR confirmado_en <= ?::timestamptz)
                        """,
                        turnoId,
                        devueltoEn)
                == 1;
    }

    /** Toma el grupo y dice si sigue en curso. El cierre del ciclo toma la misma fila: no se cruzan. */
    public boolean sigueEnCurso(DSLContext dsl, UUID grupoId) {
        return dsl.fetchOptional("SELECT estado FROM grupos.grupo WHERE id = ? FOR UPDATE", grupoId)
                .map(f -> Set.of("CONFORMADO", "ACTIVO", "EN_CURSO").contains(f.get(0, String.class)))
                .orElse(false);
    }

    public void reabrirPeriodo(DSLContext dsl, UUID periodoId) {
        dsl.execute("UPDATE grupos.periodo SET estado = 'ABIERTO' WHERE id = ? AND estado = 'LIQUIDADO'", periodoId);
    }

    /** Cierto si quedo {@code LIQUIDADO} (o ya lo estaba). Uno que no abrio o que se cancelo no se liquida. */
    public boolean liquidarPeriodo(DSLContext dsl, UUID periodoId) {
        return dsl.execute(
                        """
                        UPDATE grupos.periodo SET estado = 'LIQUIDADO'
                         WHERE id = ? AND estado IN ('ABIERTO', 'EN_GRACIA', 'CERRADO', 'LIQUIDADO')
                        """,
                        periodoId)
                == 1;
    }

    /**
     * Cierra los periodos cuyo turno no tiene a quien entregarse: el cupo quedo {@code LIBRE} porque su dueno se retiro, y ya
     * paso la fecha de entrega. Sin esto el grupo no terminaria nunca. El turno queda {@code ANULADO}; no se mueve plata.
     */
    public List<UUID> cerrarLosQueNoTienenDueno(DSLContext dsl, LocalDate hoy) {
        List<UUID> periodos = dsl.fetch(
                        """
                        UPDATE grupos.periodo p SET estado = 'CERRADO'
                         WHERE p.estado IN ('ABIERTO', 'EN_GRACIA') AND p.fecha_entrega_prevista < ?
                           AND EXISTS (SELECT 1 FROM grupos.grupo g
                                        WHERE g.id = p.grupo_id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO'))
                           AND EXISTS (SELECT 1 FROM grupos.turno t WHERE t.periodo_id = p.id)
                           AND NOT EXISTS (SELECT 1 FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id
                                            WHERE t.periodo_id = p.id AND (c.estado <> 'LIBRE' OR %s IS NOT NULL OR %s))
                        RETURNING p.id
                        """
                                .formatted(DE_QUIEN_YA_CUMPLIO, SIN_SABER_DE_QUIEN),
                        hoy)
                .map(f -> f.get(0, UUID.class));
        for (UUID periodo : periodos) {
            dsl.execute(
                    "UPDATE grupos.turno SET estado = 'ANULADO' WHERE periodo_id = ? AND estado <> 'COBRADO'", periodo);
        }
        return periodos;
    }
}
