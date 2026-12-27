package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.DocumentoDeEstadoFinanciero.Situacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code centro_costo}, {@code presupuesto}, {@code partida_presupuestaria} y
 * {@code estado_financiero_generado}.
 *
 * <p>**Un presupuesto por centro de costo y ejercicio** (R-CTB-03). Dos presupuestos
 * vigentes del mismo centro dejarian a cada area eligiendo cual mirar, y el control de
 * ejecucion perderia sentido.
 */
@Component
public class PresupuestoRepositorio {

    public UUID crearCentro(DSLContext dsl, String codigo, String nombre, String tipo) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "centro_costo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("codigo", String.class), codigo)
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("activo", Boolean.class), true)
                .execute();
        return id;
    }

    public UUID crearPresupuesto(DSLContext dsl, UUID centroId, UUID ejercicioId, String nombre, UUID creadoPor) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "presupuesto")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("centro_costo_id", UUID.class), centroId)
                .set(DSL.field("ejercicio_fiscal_id", UUID.class), ejercicioId)
                .set(DSL.field("nombre", String.class), nombre)
                .set(DSL.field("estado", String.class), "BORRADOR")
                .set(DSL.field("creado_por", UUID.class), creadoPor)
                .execute();
        return id;
    }

    public UUID agregarPartida(
            DSLContext dsl,
            UUID presupuestoId,
            UUID cuentaId,
            UUID periodoId,
            BigDecimal monto,
            String moneda,
            UUID agregadaPor) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "partida_presupuestaria")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("presupuesto_id", UUID.class), presupuestoId)
                .set(DSL.field("cuenta_contable_id", UUID.class), cuentaId)
                .set(DSL.field("periodo_contable_id", UUID.class), periodoId)
                .set(DSL.field("monto_presupuestado", BigDecimal.class), monto)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("monto_ejecutado", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("agregada_por", UUID.class), agregadaPor)
                .execute();
        return id;
    }

    /** Aprobar exige firma y fecha: {@code ck_presupuesto_aprobacion} no admite menos. */
    public boolean aprobar(DSLContext dsl, UUID presupuestoId, UUID aprobadoPor, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("erp", "presupuesto")))
                        .set(DSL.field("estado", String.class), "APROBADO")
                        .set(DSL.field("aprobado_por", UUID.class), aprobadoPor)
                        .set(DSL.field("aprobado_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class)
                                .eq(presupuestoId)
                                .and(DSL.field("estado", String.class).eq("BORRADOR")))
                        .execute()
                == 1;
    }

    /**
     * Si esa persona puede aprobarlo (R-CTB-50): ni lo creo, ni lo reconfirmo, ni le agrego partidas. Sin autor conocido no
     * se puede probar que sean dos personas. La fila queda tomada, y las partidas nuevas esperan.
     */
    public Optional<Autoria> autoriaBloqueada(DSLContext dsl, UUID presupuestoId, UUID persona) {
        return dsl
                .fetch(
                        """
                SELECT erp.fn_ctb_autor('PRESUPUESTO', p.id) AS autor,
                       EXISTS (SELECT 1 FROM erp.partida_presupuestaria a
                                WHERE a.presupuesto_id = p.id AND a.agregada_por = ?) AS agrego
                  FROM erp.presupuesto p WHERE p.id = ? FOR UPDATE OF p
                """,
                        persona,
                        presupuestoId)
                .map(f -> new Autoria(f.get("autor", UUID.class), f.get("agrego", Boolean.class)))
                .stream()
                .findFirst();
    }

    public record Autoria(UUID autor, boolean agregoPartidas) {}

    public Optional<String> estadoDelPresupuesto(DSLContext dsl, UUID presupuestoId) {
        return dsl.select(DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("erp", "presupuesto")))
                .where(DSL.field("id", UUID.class).eq(presupuestoId))
                .fetchOptional(f -> f.get("estado", String.class));
    }

    /**
     * Imputa la factura a la partida de su centro, esa cuenta, ese periodo y esa moneda (R-CTB-51), y deja escrito cuanto y donde: es lo que
     * despues permite devolverlo si la factura se anula.
     *
     * <p>Devuelve false si no hay partida: **gastar en una cuenta sin presupuestar no se
     * bloquea**, se registra sin partida. Bloquearlo pararia la operacion por un olvido
     * del area de planificacion, y el control de ejecucion existe para informar, no para
     * frenar el negocio.
     */
    public boolean imputar(
            DSLContext dsl,
            UUID facturaId,
            UUID centroId,
            UUID cuentaId,
            UUID periodoId,
            BigDecimal monto,
            String moneda) {
        return dsl.execute(
                        """
                WITH p AS (
                  UPDATE erp.partida_presupuestaria SET monto_ejecutado = monto_ejecutado + ?
                   WHERE cuenta_contable_id = ? AND periodo_contable_id = ? AND moneda = ?
                     AND presupuesto_id IN (SELECT id FROM erp.presupuesto WHERE centro_costo_id = ?)
                  RETURNING id)
                INSERT INTO erp.ejecucion_presupuestaria
                    (factura_proveedor_id, partida_presupuestaria_id, movimiento, monto, moneda, registrada_en)
                SELECT ?, p.id, 'IMPUTACION', ?, ?, now() FROM p
                """,
                        monto,
                        cuentaId,
                        periodoId,
                        moneda,
                        centroId,
                        facturaId,
                        monto,
                        moneda)
                > 0;
    }

    /**
     * Devuelve a cada partida lo que esta factura le habia gastado, aunque su mes ya haya cerrado: el presupuesto es de
     * planificacion, no del libro. Una sola vez: la segunda devolucion choca con el unico de la tabla.
     */
    public void devolver(DSLContext dsl, UUID facturaId) {
        dsl.execute(
                """
                WITH d AS (
                  INSERT INTO erp.ejecucion_presupuestaria
                      (factura_proveedor_id, partida_presupuestaria_id, movimiento, monto, moneda, registrada_en)
                  SELECT factura_proveedor_id, partida_presupuestaria_id, 'DEVOLUCION', monto, moneda, now()
                    FROM erp.ejecucion_presupuestaria WHERE factura_proveedor_id = ? AND movimiento = 'IMPUTACION'
                  RETURNING partida_presupuestaria_id, monto)
                UPDATE erp.partida_presupuestaria p SET monto_ejecutado = p.monto_ejecutado - d.monto
                  FROM d WHERE p.id = d.partida_presupuestaria_id
                """,
                facturaId);
    }

    public List<Partida> partidas(DSLContext dsl, UUID presupuestoId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("cuenta_contable_id", UUID.class),
                        DSL.field("periodo_contable_id", UUID.class),
                        DSL.field("monto_presupuestado", BigDecimal.class),
                        DSL.field("monto_ejecutado", BigDecimal.class))
                .from(DSL.table(DSL.name("erp", "partida_presupuestaria")))
                .where(DSL.field("presupuesto_id", UUID.class).eq(presupuestoId))
                .fetch(f -> new Partida(
                        f.get("id", UUID.class),
                        f.get("cuenta_contable_id", UUID.class),
                        f.get("periodo_contable_id", UUID.class),
                        f.get("monto_presupuestado", BigDecimal.class),
                        f.get("monto_ejecutado", BigDecimal.class)));
    }

    /** El ya generado de ese mes, tipo y situacion. Los de antes de sellar la situacion cuentan por la fecha del cierre. */
    public Optional<UUID> estadoDe(DSLContext dsl, UUID periodoId, String tipo, Situacion situacion) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT g.id FROM erp.estado_financiero_generado g
                 WHERE g.periodo_contable_id = ? AND g.tipo = ?
                   AND COALESCE(g.datos ->> 'situacion',
                                CASE WHEN EXISTS (SELECT 1 FROM erp.cierre_periodo_contable c
                                                   WHERE c.periodo_contable_id = g.periodo_contable_id
                                                     AND c.cerrado_en <= g.generado_en)
                                     THEN 'DEFINITIVO' ELSE 'PROVISORIO' END) = ?
                """,
                        periodoId,
                        tipo,
                        situacion.name()))
                .map(f -> f.get("id", UUID.class));
    }

    public UUID guardarEstado(
            DSLContext dsl,
            UUID periodoId,
            String tipo,
            UUID generadoPor,
            String datosJson,
            String hash,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "estado_financiero_generado")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("periodo_contable_id", UUID.class), periodoId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("generado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("generado_por", UUID.class), generadoPor)
                .set(DSL.field("datos", org.jooq.JSONB.class), org.jooq.JSONB.valueOf(datosJson))
                .set(DSL.field("hash_contenido", String.class), hash)
                .execute();
        return id;
    }

    /**
     * Las lineas de una plantilla de asiento, en su orden. Solo del esquema propio: si cada cuenta es de movimiento lo
     * dice el libro de {@code nucleo-financiero} por contrato ({@code LibroContable}, H4.S5.M1, regla 98.1.1).
     */
    public List<LineaDePlantilla> lineasDePlantilla(DSLContext dsl, UUID plantillaId) {
        return dsl.select(
                        DSL.field("orden", Short.class),
                        DSL.field("cuenta_contable_id", UUID.class),
                        DSL.field("tipo_movimiento", String.class))
                .from(DSL.table(DSL.name("erp", "linea_plantilla_asiento")))
                .where(DSL.field("plantilla_id", UUID.class).eq(plantillaId))
                .orderBy(DSL.field("orden").asc())
                .fetch(f -> new LineaDePlantilla(
                        f.get("orden", Short.class).intValue(),
                        f.get("cuenta_contable_id", UUID.class),
                        f.get("tipo_movimiento", String.class)));
    }

    public record LineaDePlantilla(int orden, UUID cuentaId, String tipoMovimiento) {}

    public record Partida(UUID id, UUID cuentaId, UUID periodoId, BigDecimal presupuestado, BigDecimal ejecutado) {}
}
