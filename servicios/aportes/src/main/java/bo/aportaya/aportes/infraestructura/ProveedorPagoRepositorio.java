package bo.aportaya.aportes.infraestructura;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code proveedor_pago}.
 *
 * <p>{@code referencia_credenciales} guarda una REFERENCIA al almacen de secretos,
 * nunca el secreto. Es una de las dieciocho prohibiciones, y la razon es simple: una
 * clave en una fila aparece despues en un respaldo, en un volcado de desarrollo y en
 * la pantalla de cualquiera con lectura.
 */
@Component
public class ProveedorPagoRepositorio {

    /** El proveedor activo que declara soportar webhook, por su codigo publico. */
    public java.util.Optional<Activo> activoConWebhook(DSLContext dsl, String codigo) {
        org.jooq.Record fila = dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .where(DSL.field("codigo", String.class).eq(codigo))
                .and(DSL.field("activo", Boolean.class).isTrue())
                .and(DSL.field("soporta_webhook", Boolean.class).isTrue())
                .fetchOne();
        return java.util.Optional.ofNullable(fila).map(f -> new Activo(f.get("id", UUID.class)));
    }

    public record Activo(UUID id) {}

    public record AltaRegistrada(UUID id, String codigo, boolean activo) {}

    public boolean existeCodigo(DSLContext dsl, String codigo) {
        return dsl.fetchCount(
                        DSL.table(DSL.name("aportes", "proveedor_pago")),
                        DSL.field("codigo").eq(codigo))
                > 0;
    }

    public UUID crear(
            DSLContext dsl,
            String codigo,
            String nombre,
            String tipo,
            String urlBase,
            String referenciaCredenciales,
            BigDecimal comisionFija,
            BigDecimal comisionPorcentual,
            boolean soportaWebhook,
            boolean soportaConsultaEstado,
            int prioridad,
            String claveIdempotencia,
            UUID creadoPor,
            String motivo,
            java.time.OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("codigo", String.class), codigo)
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("url_base", String.class), urlBase)
                .set(DSL.field("referencia_credenciales", String.class), referenciaCredenciales)
                .set(DSL.field("comision_fija", BigDecimal.class), comisionFija)
                .set(DSL.field("comision_porcentual", BigDecimal.class), comisionPorcentual)
                .set(DSL.field("soporta_webhook", Boolean.class), soportaWebhook)
                .set(DSL.field("soporta_consulta_estado", Boolean.class), soportaConsultaEstado)
                .set(DSL.field("activo", Boolean.class), false)
                .set(DSL.field("creado_por", UUID.class), creadoPor)
                .set(DSL.field("creado_en", java.time.OffsetDateTime.class), ahora)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("prioridad", Short.class), (short) prioridad)
                .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                .execute();
        return id;
    }

    public record ParaActivar(
            UUID id,
            String codigo,
            int prioridad,
            boolean activo,
            java.util.Optional<UUID> creadoPor,
            java.util.Optional<UUID> rechazadoPor) {}

    /** El proveedor, tomado hasta el fin de la transaccion: dos activaciones a la vez se ven una a la otra. */
    public java.util.Optional<ParaActivar> bloquear(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("prioridad", Short.class),
                        DSL.field("activo", Boolean.class),
                        DSL.field("creado_por", UUID.class),
                        DSL.field("rechazado_por", UUID.class))
                .from(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(f -> new ParaActivar(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("prioridad", Short.class),
                        f.get("activo", Boolean.class),
                        java.util.Optional.ofNullable(f.get("creado_por", UUID.class)),
                        java.util.Optional.ofNullable(f.get("rechazado_por", UUID.class))));
    }

    public void activar(DSLContext dsl, UUID id, UUID quien, java.time.OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .set(DSL.field("activo", Boolean.class), true)
                .set(DSL.field("activado_por", UUID.class), quien)
                .set(DSL.field("activado_en", java.time.OffsetDateTime.class), ahora)
                .where(DSL.field("id", UUID.class).eq(id))
                .and(DSL.field("activo", Boolean.class).isFalse())
                .execute();
    }

    /** F1.L1.M09 · la clave hasta el fin de la transaccion: dos reintentos del alta no corren a la vez. */
    public void bloquearIdempotencia(DSLContext dsl, String clave) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", "proveedor_pago|" + clave);
    }

    /** El alta que ya uso esa clave, si la hay (R-BIL-31). */
    public java.util.Optional<AltaRegistrada> porClave(DSLContext dsl, String clave) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("activo", Boolean.class))
                .from(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .where(DSL.field("clave_idempotencia", String.class).eq(clave))
                .fetchOptional(f -> new AltaRegistrada(
                        f.get("id", UUID.class), f.get("codigo", String.class), f.get("activo", Boolean.class)));
    }

    /**
     * Los activos, en orden de prioridad.
     *
     * <p>La salud <b>no sale de aca</b>: {@code aportes.proveedor_pago} no tiene esa
     * columna y este repositorio no la va a inventar. La aporta quien la mide, y el
     * caso de uso la recibe como entrada.
     */
    public List<Candidato> activos(DSLContext dsl) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("codigo", String.class),
                        DSL.field("prioridad", Short.class),
                        DSL.field("soporta_consulta_estado", Boolean.class))
                .from(DSL.table(DSL.name("aportes", "proveedor_pago")))
                .where(DSL.field("activo", Boolean.class).isTrue())
                .orderBy(DSL.field("prioridad").asc())
                .fetch(f -> new Candidato(
                        f.get("id", UUID.class),
                        f.get("codigo", String.class),
                        f.get("prioridad", Short.class),
                        f.get("soporta_consulta_estado", Boolean.class)));
    }

    public record Candidato(UUID id, String codigo, int prioridad, boolean soportaConsultaEstado) {}
}
