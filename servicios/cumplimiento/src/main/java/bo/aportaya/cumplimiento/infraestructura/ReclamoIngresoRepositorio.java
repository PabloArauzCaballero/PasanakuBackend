package bo.aportaya.cumplimiento.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * El ingreso de {@code reclamo_cliente} (CU-52, paso 1). El plazo y la conservacion se guardan al ingresar (R-CON-01,
 * R-CON-05). Separado de {@link ReclamoRepositorio} por el limite de 300 lineas.
 */
public class ReclamoIngresoRepositorio {

    public UUID ingresar(
            DSLContext dsl,
            String codigo,
            UUID usuarioId,
            UUID puntoId,
            String categoria,
            String producto,
            BigDecimal montoReclamado,
            String moneda,
            String descripcion,
            String canal,
            int diasHabiles,
            OffsetDateTime ingreso,
            OffsetDateTime plazoRespuesta,
            LocalDate conservarHasta) {
        return ingresar(
                        dsl,
                        codigo,
                        usuarioId,
                        puntoId,
                        categoria,
                        producto,
                        montoReclamado,
                        moneda,
                        descripcion,
                        canal,
                        diasHabiles,
                        ingreso,
                        plazoRespuesta,
                        conservarHasta,
                        null)
                .orElseThrow();
    }

    /**
     * Con {@code clave} la idempotencia es del indice unico {@code uq_reclamo_cliente_clave_idempotencia}, no de un
     * SELECT previo (regla 91.2.4): {@code Optional.empty()} si la clave ya estaba y otro pedido gano la carrera.
     */
    public Optional<UUID> ingresar(
            DSLContext dsl,
            String codigo,
            UUID usuarioId,
            UUID puntoId,
            String categoria,
            String producto,
            BigDecimal montoReclamado,
            String moneda,
            String descripcion,
            String canal,
            int diasHabiles,
            OffsetDateTime ingreso,
            OffsetDateTime plazoRespuesta,
            LocalDate conservarHasta,
            String clave) {

        UUID id = UUID.randomUUID();
        int filas = dsl.insertInto(DSL.table(DSL.name("cumplimiento", "reclamo_cliente")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("codigo", String.class), codigo)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("punto_reclamo_id", UUID.class), puntoId)
                .set(DSL.field("categoria", String.class), categoria)
                .set(DSL.field("producto", String.class), producto)
                .set(DSL.field("monto_reclamado", BigDecimal.class), montoReclamado)
                // EJEC-7b (B-10, A-7): NULL si el reclamo declaro un monto sin moneda; no se supone BOB.
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("canal_ingreso", String.class), canal)
                .set(DSL.field("estado", String.class), "INGRESADO")
                .set(DSL.field("fecha_ingreso", OffsetDateTime.class), ingreso)
                .set(DSL.field("dias_habiles_plazo", Short.class), (short) diasHabiles)
                .set(DSL.field("plazo_respuesta", OffsetDateTime.class), plazoRespuesta)
                .set(DSL.field("conservar_hasta", LocalDate.class), conservarHasta)
                .set(DSL.field("clave_idempotencia", String.class), clave)
                .onConflict(DSL.field("clave_idempotencia", String.class))
                .doNothing()
                .execute();
        return filas == 1 ? Optional.of(id) : Optional.empty();
    }

    /** El reclamo que ya nacio con esa clave, para repetir su recibo sin repetir el efecto. */
    public Optional<Previo> porClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, codigo, categoria, producto, descripcion, plazo_respuesta, dias_habiles_plazo, estado
                          FROM cumplimiento.reclamo_cliente
                         WHERE clave_idempotencia = ?
                        """,
                        clave)
                .map(r -> new Previo(
                        r.get("id", UUID.class),
                        r.get("codigo", String.class),
                        r.get("categoria", String.class),
                        r.get("producto", String.class),
                        r.get("descripcion", String.class),
                        r.get("plazo_respuesta", OffsetDateTime.class),
                        r.get("dias_habiles_plazo", Short.class).intValue(),
                        r.get("estado", String.class)));
    }

    public record Previo(
            UUID id,
            String codigo,
            String categoria,
            String producto,
            String descripcion,
            OffsetDateTime plazoRespuesta,
            int diasHabiles,
            String estado) {}
}
