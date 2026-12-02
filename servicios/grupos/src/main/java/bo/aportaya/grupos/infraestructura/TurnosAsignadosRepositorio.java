package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.TRASPASO_CUPO;
import static bo.aportaya.grupos.generado.Tables.TURNO;

import bo.aportaya.grupos.dominio.TurnoAsignado;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Los turnos del grupo con el titular actual de su cupo, en el orden asignado al iniciar. Solo lectura.
 *
 * <p>P-17.2 (Pablo, 2026-12-02): el turno es del cupo y quien recibe el cupo por traspaso (CU-64) lo hereda. La
 * {@code version} de cada turno es {@code 1 + traspasos del cupo}: crece con cada cambio de titular, es la misma si se
 * recalcula y no necesita columna propia; {@code entregas} descarta una versión menor a la que ya tiene.
 */
@Component
public class TurnosAsignadosRepositorio {

    /** Primera publicación: todavía nadie cambió de titular, así que cada turno sale con versión 1. */
    public static final long VERSION_INICIAL = 1;

    /** Todos los turnos del grupo (la publicación del inicio). */
    public List<TurnoAsignado> delGrupo(DSLContext dsl, UUID grupoId) {
        return turnos(dsl, TURNO.GRUPO_ID.eq(grupoId));
    }

    /** P-17.2 · El turno de un cupo con su titular actual; vacío si el grupo todavía no tiene turnos (antes del inicio). */
    public List<TurnoAsignado> delCupo(DSLContext dsl, UUID cupoId) {
        return turnos(dsl, TURNO.CUPO_ID.eq(cupoId));
    }

    private List<TurnoAsignado> turnos(DSLContext dsl, Condition cuales) {
        Field<Integer> traspasos = DSL.field(DSL.selectCount()
                        .from(TRASPASO_CUPO)
                        .where(TRASPASO_CUPO.CUPO_ID.eq(TURNO.CUPO_ID)))
                .as("traspasos");
        return dsl.select(
                        TURNO.ID,
                        TURNO.ORDEN_ASIGNADO,
                        TURNO.PERIODO_ID,
                        TURNO.CUPO_ID,
                        CUPO.PARTICIPANTE_ID,
                        PARTICIPANTE.USUARIO_ID,
                        traspasos)
                .from(TURNO)
                .join(CUPO)
                .on(CUPO.ID.eq(TURNO.CUPO_ID))
                .leftJoin(PARTICIPANTE)
                .on(PARTICIPANTE.ID.eq(CUPO.PARTICIPANTE_ID))
                .where(cuales)
                .orderBy(TURNO.ORDEN_ASIGNADO)
                .fetch(r -> {
                    UUID titular = r.get(CUPO.PARTICIPANTE_ID);
                    if (titular == null) {
                        // El sorteo solo baraja cupos OCUPADOS: un turno sin titular es un estado roto, no un dato.
                        throw new IllegalStateException("El turno " + r.get(TURNO.ID) + " no tiene titular");
                    }
                    UUID usuario = r.get(PARTICIPANTE.USUARIO_ID);
                    if (usuario == null) {
                        // B-56: entregas desembolsa solo al usuario del titular; sin el no se publica un turno a
                        // medias.
                        throw new IllegalStateException(
                                "El titular del turno " + r.get(TURNO.ID) + " no tiene usuario");
                    }
                    return new TurnoAsignado(
                            r.get(TURNO.ID),
                            r.get(TURNO.ORDEN_ASIGNADO),
                            r.get(TURNO.PERIODO_ID),
                            r.get(TURNO.CUPO_ID),
                            titular,
                            VERSION_INICIAL + r.get(traspasos),
                            usuario);
                });
    }
}
