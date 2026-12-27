package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.ALTA_GRUPO;
import static bo.aportaya.grupos.generado.Tables.GRUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Condicion 105 · si una persona es, o fue, de un grupo. Sin estado: una sola pregunta sobre dos tablas. */
public final class PertenenciaAlGrupoRepositorio {

    private PertenenciaAlGrupoRepositorio() {}

    /** Quien creo el grupo, o esta o estuvo en el, en cualquier estado salvo haber solo postulado o sido invitado. */
    public static Optional<Boolean> pertenece(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        if (!dsl.fetchExists(GRUPO, GRUPO.ID.eq(grupoId))) {
            return Optional.empty();
        }
        boolean loCreo =
                dsl.fetchExists(ALTA_GRUPO, ALTA_GRUPO.GRUPO_ID.eq(grupoId), ALTA_GRUPO.CREADOR_ID.eq(usuarioId));
        return Optional.of(loCreo
                || dsl.fetchExists(
                        PARTICIPANTE,
                        PARTICIPANTE.GRUPO_ID.eq(grupoId),
                        PARTICIPANTE.USUARIO_ID.eq(usuarioId),
                        PARTICIPANTE.ESTADO.notIn("INVITADO", "POSTULANTE")));
    }
}
