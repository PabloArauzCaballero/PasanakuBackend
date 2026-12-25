package bo.aportaya.inversiones.infraestructura;

import static bo.aportaya.inversiones.infraestructura.Sql.f;
import static bo.aportaya.inversiones.infraestructura.Sql.t;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code resolucion_orden}: el cierre a mano de una orden que el aliado no contesta (R-INV-12). Lo pedido no se edita; las
 * transiciones llevan su condicion en la escritura, asi que de dos personas a la vez gana una.
 */
@Component
public class ResolucionRepositorio {

    public record Resolucion(
            UUID id,
            UUID ordenId,
            String desenlace,
            String comprobante,
            String motivo,
            Optional<String> confirmacion,
            String clave,
            String estado,
            UUID solicitadaPor,
            OffsetDateTime solicitadaEn,
            Optional<UUID> resueltaPor,
            Optional<OffsetDateTime> resueltaEn,
            Optional<String> motivoDescarte,
            Optional<OffsetDateTime> confirmacionTardiaEn) {

        public boolean pendiente() {
            return "SOLICITADA".equals(estado);
        }
    }

    /** @return {@code false} si la orden ya tiene un pedido vivo o la clave ya se uso: lo decide la base. */
    public boolean solicitar(
            DSLContext dsl,
            UUID id,
            UUID ordenId,
            String desenlace,
            String comprobante,
            String motivo,
            Optional<String> confirmacion,
            String clave,
            UUID quien,
            OffsetDateTime ahora) {
        return dsl.insertInto(t("resolucion_orden"))
                        .set(f("id", UUID.class), id)
                        .set(f("orden_inversion_id", UUID.class), ordenId)
                        .set(f("desenlace", String.class), desenlace)
                        .set(f("comprobante", String.class), comprobante)
                        .set(f("motivo", String.class), motivo)
                        .set(
                                f("confirmacion", JSONB.class),
                                confirmacion.map(JSONB::valueOf).orElse(null))
                        .set(f("clave_idempotencia", String.class), clave)
                        .set(f("estado", String.class), "SOLICITADA")
                        .set(f("solicitada_por", UUID.class), quien)
                        .set(f("solicitada_en", OffsetDateTime.class), ahora)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    public Optional<Resolucion> porId(DSLContext dsl, UUID id) {
        return una(dsl, f("id", UUID.class).eq(id));
    }

    public Optional<Resolucion> porClave(DSLContext dsl, String clave) {
        return una(dsl, f("clave_idempotencia", String.class).eq(clave));
    }

    /** ¿Hay un pedido esperando a la segunda persona? Mientras lo haya, la orden no se vuelve a mandar al aliado. */
    public boolean hayPendiente(DSLContext dsl, UUID ordenId) {
        return dsl.fetchExists(
                t("resolucion_orden"),
                f("orden_inversion_id", UUID.class)
                        .eq(ordenId)
                        .and(f("estado", String.class).eq("SOLICITADA")));
    }

    /** Las vivas (pedidas o aplicadas) de estas ordenes; una por orden como mucho. */
    public List<Resolucion> vivas(DSLContext dsl, Collection<UUID> ordenes) {
        return dsl.selectFrom(t("resolucion_orden"))
                .where(f("orden_inversion_id", UUID.class).in(ordenes))
                .and(f("estado", String.class).ne("DESCARTADA"))
                .fetch(this::resolucion);
    }

    public boolean aplicar(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        return terminar(dsl, f("id", UUID.class).eq(id), "APLICADA", quien, null, ahora);
    }

    public boolean descartar(DSLContext dsl, UUID id, UUID quien, String motivo, OffsetDateTime ahora) {
        return terminar(dsl, f("id", UUID.class).eq(id), "DESCARTADA", quien, motivo, ahora);
    }

    /** El aliado contesto antes que la segunda persona: manda su respuesta. */
    public void descartarPendiente(DSLContext dsl, UUID ordenId, String motivo, OffsetDateTime ahora) {
        terminar(dsl, f("orden_inversion_id", UUID.class).eq(ordenId), "DESCARTADA", null, motivo, ahora);
    }

    /** El aliado confirmo una orden cuya plata ya se devolvio: queda a la vista, no cobra ni confirma nada. */
    public boolean anotarTardia(DSLContext dsl, UUID ordenId, String confirmacion, OffsetDateTime ahora) {
        return dsl.update(t("resolucion_orden"))
                        .set(f("confirmacion_tardia", JSONB.class), JSONB.valueOf(confirmacion))
                        .set(f("confirmacion_tardia_en", OffsetDateTime.class), ahora)
                        .where(f("orden_inversion_id", UUID.class).eq(ordenId))
                        .and(f("estado", String.class).eq("APLICADA"))
                        .and(f("desenlace", String.class).eq("NO_INVERTIDA"))
                        .and(f("confirmacion_tardia_en", OffsetDateTime.class).isNull())
                        .execute()
                == 1;
    }

    private boolean terminar(
            DSLContext dsl, Condition cual, String estado, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.update(t("resolucion_orden"))
                        .set(f("estado", String.class), estado)
                        .set(f("resuelta_por", UUID.class), quien)
                        .set(f("resuelta_en", OffsetDateTime.class), ahora)
                        .set(f("motivo_descarte", String.class), motivo)
                        .where(cual)
                        .and(f("estado", String.class).eq("SOLICITADA"))
                        .execute()
                == 1;
    }

    private Optional<Resolucion> una(DSLContext dsl, Condition cual) {
        return dsl.selectFrom(t("resolucion_orden")).where(cual).fetchOptional(this::resolucion);
    }

    private Resolucion resolucion(Record r) {
        return new Resolucion(
                r.get("id", UUID.class),
                r.get("orden_inversion_id", UUID.class),
                r.get("desenlace", String.class),
                r.get("comprobante", String.class),
                r.get("motivo", String.class),
                Optional.ofNullable(r.get("confirmacion", JSONB.class)).map(JSONB::data),
                r.get("clave_idempotencia", String.class),
                r.get("estado", String.class),
                r.get("solicitada_por", UUID.class),
                r.get("solicitada_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelta_por", UUID.class)),
                Optional.ofNullable(r.get("resuelta_en", OffsetDateTime.class)),
                Optional.ofNullable(r.get("motivo_descarte", String.class)),
                Optional.ofNullable(r.get("confirmacion_tardia_en", OffsetDateTime.class)));
    }
}
