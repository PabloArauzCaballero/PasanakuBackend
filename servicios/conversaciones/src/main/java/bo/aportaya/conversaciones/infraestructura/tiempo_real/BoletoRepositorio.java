package bo.aportaya.conversaciones.infraestructura.tiempo_real;

import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code boleto_tiempo_real} (R-CHT-07): un uso, vigencia corta, solo el hash. */
@Component
public class BoletoRepositorio {

    private static final org.jooq.Table<Record> BOLETO = DSL.table(DSL.name("conversaciones", "boleto_tiempo_real"));

    public void emitir(
            DSLContext dsl,
            UUID usuarioId,
            UUID sesionId,
            AmbitoDeBoleto ambito,
            String hash,
            OffsetDateTime emitido,
            OffsetDateTime vence) {
        dsl.insertInto(BOLETO)
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("sesion_id", UUID.class), sesionId)
                .set(DSL.field("ambito", String.class), ambito.name())
                .set(DSL.field("hash_boleto", String.class), hash)
                .set(DSL.field("emitido_en", OffsetDateTime.class), emitido)
                .set(DSL.field("vence_en", OffsetDateTime.class), vence)
                .execute();
    }

    /**
     * Serializa la emision de UNA persona hasta el fin de la transaccion (regla 96.3.1, R0 de #642 hallazgo 9): sin
     * esto, dos pedidos simultaneos cuentan el mismo numero y los dos insertan (21 con el tope en 20).
     */
    public void bloquearEmision(DSLContext dsl, UUID usuarioId) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))", "boleto_tiempo_real:" + usuarioId);
    }

    /** Cuantos boletos pidio la persona desde {@code desde} (tope de emision, 429). */
    public int emitidosDesde(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchCount(
                BOLETO,
                DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("emitido_en", OffsetDateTime.class).ge(desde)));
    }

    /**
     * Consume el boleto con la precondicion EN la escritura (regla 96.3.2): sin consumir y vigente. Dos conexiones con
     * el mismo boleto: una sola actualiza la fila, la otra no ve nada. No hay {@code SELECT} previo.
     */
    public Optional<Titular> consumir(DSLContext dsl, String hash, OffsetDateTime ahora) {
        Record fila = dsl.update(BOLETO)
                .set(DSL.field("consumido_en", OffsetDateTime.class), ahora)
                .where(DSL.field("hash_boleto", String.class).eq(hash))
                .and(DSL.field("consumido_en").isNull())
                .and(DSL.field("vence_en", OffsetDateTime.class).gt(ahora))
                .returning(
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("sesion_id", UUID.class),
                        DSL.field("ambito", String.class))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Titular(
                        f.get("usuario_id", UUID.class),
                        f.get("sesion_id", UUID.class),
                        AmbitoDeBoleto.de(f.get("ambito", String.class))));
    }

    public record Titular(UUID usuarioId, UUID sesionId, AmbitoDeBoleto ambito) {}
}
