package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.TURNO;

import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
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
        return dsl.select(PARTICIPANTE.ID)
                .from(TURNO)
                .join(CUPO)
                .on(CUPO.ID.eq(TURNO.CUPO_ID))
                .leftJoin(PARTICIPANTE)
                .on(PARTICIPANTE.ID.eq(CUPO.PARTICIPANTE_ID))
                .and(PARTICIPANTE.ESTADO.in(
                        EstadoDeParticipante.VINCULADOS.stream().map(Enum::name).toList()))
                .where(TURNO.ID.eq(turnoId))
                .fetchOptional(f -> Optional.ofNullable(f.value1()));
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

    /** Guarda con que entrega se cobro y quien: el reparto del cierre (CU-215) mira en el libro cuanto salio por esa entrega. */
    public void cobrar(DSLContext dsl, UUID turnoId, UUID entregaId, UUID participanteId) {
        dsl.execute(
                """
                UPDATE grupos.turno SET estado = 'COBRADO', entrega_id = ?, cobrado_por = ?
                 WHERE id = ? AND estado <> 'COBRADO'
                """,
                entregaId,
                participanteId,
                turnoId);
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
                                            WHERE t.periodo_id = p.id AND c.estado <> 'LIBRE')
                        RETURNING p.id
                        """,
                        hoy)
                .map(f -> f.get(0, UUID.class));
        for (UUID periodo : periodos) {
            dsl.execute(
                    "UPDATE grupos.turno SET estado = 'ANULADO' WHERE periodo_id = ? AND estado <> 'COBRADO'", periodo);
        }
        return periodos;
    }
}
