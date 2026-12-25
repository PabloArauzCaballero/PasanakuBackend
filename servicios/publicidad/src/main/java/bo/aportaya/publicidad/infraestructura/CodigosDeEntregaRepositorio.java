package bo.aportaya.publicidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code codigo_de_entrega} (CU-160, R-PUB-20): un codigo vigente por compra. Quien llama ya bloqueo la compra, asi que
 * emitir, contar un intento y usar no se cruzan; la unicidad y el cierre terminal los sostiene ademas la base.
 */
@Component
public class CodigosDeEntregaRepositorio {

    public void emitir(DSLContext dsl, UUID compraId, String huella, OffsetDateTime ahora, OffsetDateTime vence) {
        dsl.execute(
                """
                UPDATE publicidad.codigo_de_entrega SET anulado_en = ?::timestamptz
                 WHERE compra_a_aliado_id = ?::uuid AND usado_en IS NULL AND anulado_en IS NULL
                """,
                ahora,
                compraId);
        dsl.execute(
                """
                INSERT INTO publicidad.codigo_de_entrega
                    (id, compra_a_aliado_id, codigo_hash, emitido_en, vence_en, intentos)
                VALUES (gen_random_uuid(), ?::uuid, ?, ?::timestamptz, ?::timestamptz, 0)
                """,
                compraId,
                huella,
                ahora,
                vence);
    }

    public Optional<Codigo> vigente(DSLContext dsl, UUID compraId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT id, codigo_hash, vence_en, intentos FROM publicidad.codigo_de_entrega
                         WHERE compra_a_aliado_id = ?::uuid AND usado_en IS NULL AND anulado_en IS NULL
                        """,
                        compraId))
                .map(f -> new Codigo(
                        f.get("id", UUID.class),
                        f.get("codigo_hash", String.class),
                        f.get("vence_en", OffsetDateTime.class),
                        f.get("intentos", Integer.class)));
    }

    public void contarIntento(DSLContext dsl, UUID codigoId) {
        dsl.execute("UPDATE publicidad.codigo_de_entrega SET intentos = intentos + 1 WHERE id = ?::uuid", codigoId);
    }

    public boolean usar(DSLContext dsl, UUID codigoId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.codigo_de_entrega SET usado_en = ?::timestamptz
                         WHERE id = ?::uuid AND usado_en IS NULL AND anulado_en IS NULL AND vence_en > ?::timestamptz
                        """,
                        ahora,
                        codigoId,
                        ahora)
                == 1;
    }

    public record Codigo(UUID id, String huella, OffsetDateTime venceEn, int intentos) {}
}
