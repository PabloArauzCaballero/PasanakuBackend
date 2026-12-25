package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code tercero_comercial}, {@code orden_compra}, {@code factura_proveedor} y
 * {@code pago_a_proveedor}.
 *
 * <p>**Quien aprueba una factura no autoriza su pago** (R-CTB-05, lo verifica
 * {@code fn_ctb_segregacion_pago}). Es el control mas viejo de la contabilidad y sigue
 * siendo el que mas fraude interno evita: una sola persona que aprueba y paga puede
 * inventarse un proveedor.
 *
 * <p>Y **una factura por proveedor y numero** ({@code uq_factura_proveedor_numero}): la
 * misma factura cargada dos veces se paga dos veces.
 */
@Component
public class ComprasRepositorio {

    /** Un pago anulado no cuenta; uno con la anulacion pendiente, si (R-CTB-18). */
    private static final org.jooq.Condition PAGO_VIGENTE = DSL.condition("NOT erp.fn_ctb_anulado('PAGO', id)");

    public UUID altaDeTercero(
            DSLContext dsl,
            String tipo,
            String razonSocial,
            String numeroDocumento,
            String email,
            UUID cuentaContableId,
            UUID creadoPor) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "tercero_comercial")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("razon_social", String.class), razonSocial)
                .set(DSL.field("numero_documento", String.class), numeroDocumento)
                .set(DSL.field("email", String.class), email)
                .set(DSL.field("cuenta_contable_id", UUID.class), cuentaContableId)
                .set(DSL.field("creado_por", UUID.class), creadoPor)
                .set(DSL.field("estado", String.class), "ACTIVO")
                .execute();
        return id;
    }

    /**
     * El tercero de ese documento, escrito como se escriba (R-CTB-04). Toma el candado del documento: de dos altas a la vez,
     * la segunda ve la primera. Si de antes hay dos parecidos, gana el escrito igual.
     */
    public Optional<Tercero> terceroPorDocumento(DSLContext dsl, String numeroDocumento) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended('tercero_documento|' || erp.fn_ctb_normalizar(?), 0::bigint))",
                numeroDocumento);
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("razon_social", String.class))
                .from(DSL.table(DSL.name("erp", "tercero_comercial")))
                .where(DSL.condition(
                        "erp.fn_ctb_normalizar(numero_documento) = erp.fn_ctb_normalizar(?)", numeroDocumento))
                .orderBy(
                        DSL.field("numero_documento = ?", Boolean.class, numeroDocumento)
                                .desc(),
                        DSL.field("id"))
                .limit(1)
                .fetchOptional(f -> new Tercero(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("razon_social", String.class)));
    }

    public Optional<Tercero> terceroPorId(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("razon_social", String.class))
                .from(DSL.table(DSL.name("erp", "tercero_comercial")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Tercero(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("razon_social", String.class)));
    }

    /** Alta de la factura. Nace sin aprobar y dice quien la cargo: aprobarla es otra fila, de otra persona (R-CTB-15). */
    public UUID registrarFactura(
            DSLContext dsl,
            UUID terceroId,
            UUID ordenId,
            UUID centroCostoId,
            String numeroFactura,
            LocalDate emision,
            LocalDate vencimiento,
            BigDecimal monto,
            String moneda,
            UUID registradaPor,
            UUID correccionDe,
            UUID cuentaGastoId,
            BigDecimal ivaDeclarado) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "factura_proveedor")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("tercero_comercial_id", UUID.class), terceroId)
                .set(DSL.field("orden_compra_id", UUID.class), ordenId)
                .set(DSL.field("centro_costo_id", UUID.class), centroCostoId)
                .set(DSL.field("numero_factura", String.class), numeroFactura)
                .set(DSL.field("fecha_emision", LocalDate.class), emision)
                .set(DSL.field("fecha_vencimiento", LocalDate.class), vencimiento)
                .set(DSL.field("monto", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                // `monto_pagado` queda en cero PARA SIEMPRE: la tabla es append-only.
                // Lo pagado se deriva de `pago_a_proveedor`, que es donde realmente
                // esta el hecho.
                .set(DSL.field("monto_pagado", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("estado", String.class), "REGISTRADA")
                .set(DSL.field("registrada_por", UUID.class), registradaPor)
                .set(DSL.field("correccion_de", UUID.class), correccionDe)
                .set(DSL.field("cuenta_gasto_id", UUID.class), cuentaGastoId)
                .set(DSL.field("iva_declarado", BigDecimal.class), ivaDeclarado)
                .execute();
        return id;
    }

    /** La ultima factura anulada de ese proveedor con ese numero: la nueva es su correccion (R-CTB-18). */
    public Optional<UUID> anuladaConElNumero(DSLContext dsl, UUID terceroId, String numeroFactura) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT f.id FROM erp.factura_proveedor f
                 WHERE f.tercero_comercial_id = ?
                   AND erp.fn_ctb_normalizar_factura(f.numero_factura) = erp.fn_ctb_normalizar_factura(?) AND erp.fn_ctb_anulado('FACTURA', f.id)
                   AND NOT EXISTS (SELECT 1 FROM erp.factura_proveedor c WHERE c.correccion_de = f.id)
                """,
                        terceroId,
                        numeroFactura))
                .map(f -> f.get(0, UUID.class));
    }

    /**
     * La factura con bloqueo de fila y **lo pagado derivado de sus pagos**.
     *
     * <p>{@code monto_pagado} no sirve: la tabla es append-only y esa columna se queda
     * en cero para siempre. Lo pagado es la suma de {@code pago_a_proveedor}, que es
     * donde esta el hecho.
     *
     * <p>El saldo se decide leyendo esa suma: sin bloquear, dos pagos simultaneos leen el
     * mismo total y **los dos pasan**. El error saldria del sistema como dos transferencias
     * antes de que nadie lo note. El candado es consultivo por factura y no {@code FOR UPDATE},
     * porque PostgreSQL exige UPDATE para bloquear la fila y {@code svc_erp} no lo tiene sobre
     * una tabla append-only: respondia 42501 (ADR-093). La lectura va DESPUES del candado.
     */
    public Optional<FacturaBloqueada> facturaBloqueada(DSLContext dsl, UUID id) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", "factura_proveedor|" + id);
        // La aprobacion es otra fila; `aprobada_por` de la factura es la de las anteriores a esa tabla.
        var factura = dsl.fetchOne(
                """
                SELECT f.id, f.tercero_comercial_id, f.numero_factura, f.fecha_emision, f.centro_costo_id, f.monto,
                       f.cuenta_gasto_id, f.moneda, CASE WHEN erp.fn_ctb_anulado('FACTURA', f.id) THEN 'ANULADA' ELSE f.estado END AS estado,
                       erp.fn_ctb_anulacion_pendiente('FACTURA', f.id) AS anulacion_pendiente,
                       f.orden_compra_id IS NOT NULL AS con_orden,
                       coalesce(a.aprobada_por, f.aprobada_por) AS aprobada_por,
                       erp.fn_ctb_espera_segunda(f.id) AS espera_segunda,
                       (SELECT s.aprobada_por FROM erp.segunda_aprobacion_factura s WHERE s.factura_proveedor_id = f.id) AS segunda,
                       erp.fn_ctb_autor('FACTURA', f.id) AS registrada_por,
                       erp.fn_ctb_autor('ORDEN', f.orden_compra_id) AS solicitada_por,
                       erp.fn_ctb_autor('PROVEEDOR', f.tercero_comercial_id) AS proveedor_creado_por
                  FROM erp.factura_proveedor f
                  LEFT JOIN erp.aprobacion_factura_proveedor a ON a.factura_proveedor_id = f.id
                 WHERE f.id = ?
                """,
                id);
        if (factura == null) {
            return Optional.empty();
        }
        BigDecimal pagado = dsl.select(DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO)
                        .as("pagado"))
                .from(DSL.table(DSL.name("erp", "pago_a_proveedor")))
                .where(DSL.field("factura_proveedor_id", UUID.class).eq(id).and(PAGO_VIGENTE))
                .fetchOne(f -> f.get("pagado", BigDecimal.class));

        return Optional.of(new FacturaBloqueada(
                factura.get("id", UUID.class),
                factura.get("fecha_emision", LocalDate.class),
                factura.get("centro_costo_id", UUID.class),
                factura.get("cuenta_gasto_id", UUID.class),
                factura.get("monto", BigDecimal.class),
                factura.get("moneda", String.class),
                pagado,
                factura.get("estado", String.class),
                factura.get("anulacion_pendiente", Boolean.class),
                factura.get("espera_segunda", Boolean.class),
                new FacturaBloqueada.Personas(
                        factura.get("registrada_por", UUID.class),
                        factura.get("solicitada_por", UUID.class),
                        factura.get("proveedor_creado_por", UUID.class),
                        factura.get("aprobada_por", UUID.class),
                        factura.get("segunda", UUID.class),
                        factura.get("con_orden", Boolean.class))));
    }

    public void aprobar(DSLContext dsl, UUID facturaId, UUID aprobadaPor, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("erp", "aprobacion_factura_proveedor")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("factura_proveedor_id", UUID.class), facturaId)
                .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                .set(DSL.field("aprobada_en", OffsetDateTime.class), ahora)
                .execute();
    }

    /** La otra firma de una compra grande (R-CTB-55). */
    public void aprobarOtraVez(DSLContext dsl, UUID facturaId, UUID aprobadaPor, OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("erp", "segunda_aprobacion_factura")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("factura_proveedor_id", UUID.class), facturaId)
                .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                .set(DSL.field("aprobada_en", OffsetDateTime.class), ahora)
                .execute();
    }

    /** Si la aprobacion recien escrita pide otra firma: lo decide la base, contra el tope de hoy. */
    public boolean esperaSegunda(DSLContext dsl, UUID facturaId) {
        return dsl.fetchOne("SELECT erp.fn_ctb_espera_segunda(?)", facturaId).get(0, Boolean.class);
    }

    /** Si ese comprobante ya respalda otro pago, comparado como lo compara la base (R-CTB-16). */
    public boolean comprobanteUsado(DSLContext dsl, String formaPago, String numeroComprobante) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM erp.pago_a_proveedor
                                        WHERE forma_pago = ?
                                          AND erp.fn_ctb_normalizar(numero_comprobante) = erp.fn_ctb_normalizar(?))
                        """,
                        formaPago,
                        numeroComprobante)
                .get(0, Boolean.class);
    }

    /**
     * El pago ya registrado con esa clave para esa factura, si existe (R-CTB-11). La
     * clave se ampara en la factura: la misma clave en otra factura es otro pago.
     */
    public Optional<Pago> pagoPorClave(DSLContext dsl, UUID facturaId, UUID clave) {
        return dsl.select(
                        DSL.field("erp.fn_ctb_anulado('PAGO', id)", Boolean.class)
                                .as("anulado"),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("forma_pago", String.class),
                        DSL.field("numero_comprobante", String.class),
                        DSL.field("autorizado_por", UUID.class),
                        DSL.field("fecha_pago", OffsetDateTime.class))
                .from(DSL.table(DSL.name("erp", "pago_a_proveedor")))
                .where(DSL.field("factura_proveedor_id", UUID.class)
                        .eq(facturaId)
                        .and(DSL.field("clave_idempotencia", UUID.class).eq(clave)))
                .fetchOptional(f -> new Pago(
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("forma_pago", String.class),
                        f.get("numero_comprobante", String.class),
                        f.get("autorizado_por", UUID.class),
                        f.get("fecha_pago", OffsetDateTime.class),
                        f.get("anulado", Boolean.class)));
    }

    /**
     * Lo pagado de la factura hasta un pago inclusive, para devolver en el reintento lo
     * que devolvio el original aunque despues hayan entrado otros pagos. Se mide por
     * {@code fecha_pago}: los pagos de una factura se escriben bajo su candado,
     * uno detras de otro.
     */
    public BigDecimal pagadoHasta(DSLContext dsl, UUID facturaId, OffsetDateTime hasta) {
        return dsl.select(DSL.coalesce(DSL.sum(DSL.field("monto", BigDecimal.class)), BigDecimal.ZERO)
                        .as("pagado"))
                .from(DSL.table(DSL.name("erp", "pago_a_proveedor")))
                .where(DSL.field("factura_proveedor_id", UUID.class)
                        .eq(facturaId)
                        .and(DSL.field("fecha_pago", OffsetDateTime.class).le(hasta))
                        .and(PAGO_VIGENTE))
                .fetchOne(f -> f.get("pagado", BigDecimal.class));
    }

    public UUID pagar(
            DSLContext dsl,
            UUID facturaId,
            BigDecimal monto,
            String moneda,
            String formaPago,
            String numeroComprobante,
            UUID autorizadoPor,
            UUID claveIdempotencia,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "pago_a_proveedor")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("factura_proveedor_id", UUID.class), facturaId)
                .set(DSL.field("monto", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("fecha_pago", OffsetDateTime.class), ahora)
                .set(DSL.field("forma_pago", String.class), formaPago)
                .set(DSL.field("numero_comprobante", String.class), numeroComprobante)
                .set(DSL.field("autorizado_por", UUID.class), autorizadoPor)
                .set(DSL.field("clave_idempotencia", UUID.class), claveIdempotencia)
                .execute();

        // La factura NO se toca: es append-only. Su estado se deriva de la suma de sus
        // pagos, y esa suma es la que manda.
        return id;
    }

    public record Pago(
            BigDecimal monto,
            String moneda,
            String formaPago,
            String numeroComprobante,
            UUID autorizadoPor,
            OffsetDateTime fechaPago,
            boolean anulado) {}

    public record Tercero(UUID id, String tipo, String estado, String razonSocial) {}
}
