package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.FACTOR_MFA;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * CU-195 · Los codigos de respaldo en {@code factor_mfa} (tipo {@code RESPALDO}), una fila por codigo.
 *
 * <p>{@code secreto_cifrado} guarda el HMAC-SHA256 del codigo con una llave que vive fuera de la base, atado al id del
 * titular: el valor no se puede recuperar y el mismo codigo en otra cuenta da otro hash. {@code activo} es «sin usar» y
 * {@code ultimo_uso_en}, cuando se gasto. Nada se borra: {@code svc_identidad} no tiene DELETE sobre esta tabla.
 */
@Component
public class CodigosDeRespaldoRepositorio {

    static final String RESPALDO = "RESPALDO";
    private static final String PREFIJO = "hmac:v1:";
    /** La columna lo exige; el hash no usa las llaves de {@code LlavesDeFactor}. */
    private static final short VERSION = 1;

    private final SecretoDeInvitacion secretos;

    public CodigosDeRespaldoRepositorio(SecretoDeInvitacion secretos) {
        this.secretos = secretos;
    }

    /** Apaga los que quedaban y guarda el juego nuevo, en la transaccion de quien llama. */
    public void reemplazar(DSLContext dsl, UUID usuarioId, List<String> normalizados, OffsetDateTime ahora) {
        dsl.update(FACTOR_MFA)
                .set(FACTOR_MFA.ACTIVO, false)
                .where(FACTOR_MFA.USUARIO_ID.eq(usuarioId))
                .and(FACTOR_MFA.TIPO.eq(RESPALDO))
                .and(FACTOR_MFA.ACTIVO.isTrue())
                .execute();
        var alta = dsl.insertInto(
                FACTOR_MFA,
                FACTOR_MFA.USUARIO_ID,
                FACTOR_MFA.TIPO,
                FACTOR_MFA.SECRETO_CIFRADO,
                FACTOR_MFA.VERSION_LLAVE,
                FACTOR_MFA.ACTIVO,
                FACTOR_MFA.ES_PRINCIPAL,
                FACTOR_MFA.CONFIRMADO_EN);
        for (String codigo : normalizados) {
            alta = alta.values(usuarioId, RESPALDO, hash(usuarioId, codigo), VERSION, true, false, ahora);
        }
        alta.execute();
    }

    /** Un solo uso con la precondicion en la escritura: de dos que presentan el mismo codigo, gana uno. */
    public boolean gastar(DSLContext dsl, UUID usuarioId, String normalizado, OffsetDateTime ahora) {
        return dsl.update(FACTOR_MFA)
                        .set(FACTOR_MFA.ACTIVO, false)
                        .set(FACTOR_MFA.ULTIMO_USO_EN, ahora)
                        .where(FACTOR_MFA.USUARIO_ID.eq(usuarioId))
                        .and(FACTOR_MFA.TIPO.eq(RESPALDO))
                        .and(FACTOR_MFA.ACTIVO.isTrue())
                        .and(FACTOR_MFA.SECRETO_CIFRADO.eq(hash(usuarioId, normalizado)))
                        .execute()
                == 1;
    }

    public int disponibles(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchCount(DSL.selectOne()
                .from(FACTOR_MFA)
                .where(FACTOR_MFA.USUARIO_ID.eq(usuarioId))
                .and(FACTOR_MFA.TIPO.eq(RESPALDO))
                .and(FACTOR_MFA.ACTIVO.isTrue()));
    }

    private String hash(UUID usuarioId, String normalizado) {
        return PREFIJO + secretos.firmar("codigo-respaldo", usuarioId + ":" + normalizado);
    }
}
