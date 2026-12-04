package bo.aportaya.kyc.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * H4.S3.M4 · la escritura de la decision humana sobre un expediente, ahora en {@code kyc.verificacion_kyc}.
 *
 * <p>Es el {@code RevisionRepositorio.resolver} de identidad SIN la activacion de la cuenta: activar la cuenta y asignar
 * el rol base ya no es de kyc, es de identidad, que lo hace al consumir {@code kyc.verificacion_resuelta}
 * ({@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}). La precondicion va en la escritura (regla 96.3.2):
 * un expediente ya resuelto no se vuelve a decidir, porque se pisaria quien lo reviso y cuando.
 */
@Repository
public class ResolucionRepositorio {

    /** Lo que la decision escribio: es lo que necesita el aviso a identidad, sin datos de personas. */
    public record Resolucion(UUID verificacionId, UUID usuarioId, String estado, String nivelSolicitado) {}

    public Resolucion resolver(
            DSLContext dsl, UUID verificacionId, String estado, String motivo, UUID revisor, OffsetDateTime ahora) {
        var fila = dsl.resultQuery(
                        """
                        UPDATE kyc.verificacion_kyc
                           SET estado = ?, motivo_rechazo = ?, revisada_por = ?, resuelta_en = ?::timestamptz
                         WHERE id = ? AND estado IN ('PENDIENTE', 'EN_REVISION')
                        RETURNING usuario_id, nivel_solicitado
                        """,
                        estado,
                        motivo,
                        revisor,
                        ahora,
                        verificacionId)
                .fetchOne();
        if (fila == null) {
            throw new ErrorDeNegocio(CodigoError.de(1, 8), "Ese expediente ya fue resuelto.");
        }
        return new Resolucion(
                verificacionId, fila.get("usuario_id", UUID.class), estado, fila.get("nivel_solicitado", String.class));
    }
}
