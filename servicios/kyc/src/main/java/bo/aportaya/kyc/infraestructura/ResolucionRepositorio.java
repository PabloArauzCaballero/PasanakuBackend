package bo.aportaya.kyc.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Optional;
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
    public record Resolucion(
            UUID verificacionId,
            UUID usuarioId,
            String estado,
            String nivelSolicitado,
            Optional<OffsetDateTime> primeraAprobacion) {}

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
        UUID usuarioId = fila.get("usuario_id", UUID.class);
        // El documento declarado se resuelve con el expediente, en la MISMA transaccion: el cotejo de titularidad
        // (RegistroRepositorio.hashDelDocumento) solo cuenta un documento APROBADO, y sin esto nadie con KYC aprobado
        // podria registrar la cuenta donde cobra (AP-CU18-01 con la persona correcta).
        dsl.execute(
                "UPDATE kyc.documento_identidad SET estado = ? WHERE usuario_id = ? AND estado = 'EN_REVISION'",
                "APROBADA".equals(estado) ? "APROBADA" : "RECHAZADA",
                usuarioId);
        // Con la decision ya escrita: en la primera aprobacion es esta misma, y en una renovacion la que ya tenia.
        var primera = dsl.fetchOne(
                        "SELECT min(resuelta_en) FROM kyc.verificacion_kyc WHERE usuario_id = ? AND estado = 'APROBADA'",
                        usuarioId)
                .get(0, OffsetDateTime.class);
        return new Resolucion(
                verificacionId,
                usuarioId,
                estado,
                fila.get("nivel_solicitado", String.class),
                Optional.ofNullable(primera));
    }
}
