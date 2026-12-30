package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code fondo_garantia}, sus movimientos, las coberturas y las deudas que dejan.
 *
 * <p>{@code movimiento_fondo} es **append-only**: el saldo del fondo se deriva de sus
 * movimientos, y cada uno lleva el saldo resultante. Corregir un movimiento en el lugar
 * borraria la historia de por que el fondo tiene lo que tiene.
 *
 * <p>Una cobertura por expediente y una por obligacion: cubrir dos veces el mismo
 * incumplimiento vacia el fondo por un solo caso.
 */
@Component
public class FondoRepositorio {

    public Optional<Fondo> delGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("garantia", "fondo_garantia")))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .fetchOptional(this::aFondo);
    }

    /** Con candado: dos coberturas simultaneas no pueden gastar el mismo saldo. */
    public Optional<Fondo> bloquear(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("garantia", "fondo_garantia")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(this::aFondo);
    }

    /**
     * Un movimiento del fondo, con el saldo que deja.
     *
     * <p>Es append-only: el saldo se DERIVA de la cadena de movimientos. Guardar el
     * resultante en cada uno es lo que permite reconstruir el fondo en cualquier fecha
     * pasada sin recalcular todo desde el principio.
     *
     * <p><b>Contrato de idempotencia (B-02 · R-GAR-14, R1-03):</b> la {@code claveIdempotencia} la da QUIEN conoce el
     * hecho que mueve el fondo — el repositorio no la deriva, porque no sabe si {@code referencia_id} identifica un
     * hecho unico (un {@code APORTE_PERIODICO} con el participante como referencia se repite cada periodo). Es
     * obligatoria: {@code null} o en blanco lanza {@link IllegalArgumentException} sin escribir nada. El resultado
     * VACIO significa "ese hecho ya estaba registrado con esa clave" y no se escribio nada: el llamador DEBE mirarlo
     * y no mover el saldo. Una clave mal elegida (que junte dos hechos) hace que el segundo vuelva vacio.
     */
    public Optional<UUID> registrarMovimiento(
            DSLContext dsl,
            UUID fondoId,
            String tipo,
            Dinero monto,
            Dinero saldoResultante,
            String referenciaTipo,
            UUID referenciaId,
            String descripcion,
            UUID registradoPor,
            String claveIdempotencia,
            OffsetDateTime ahora) {

        if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
            throw new IllegalArgumentException("Un movimiento del fondo exige la clave del hecho que lo dispara.");
        }
        // ON CONFLICT DO NOTHING captura uq_movimiento_fondo_clave sin abortar la transaccion y devuelve vacio.
        UUID id = UUID.randomUUID();
        var clave = DSL.field("clave_idempotencia", String.class);
        return dsl.insertInto(DSL.table(DSL.name("garantia", "movimiento_fondo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("fondo_id", UUID.class), fondoId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("monto", BigDecimal.class), monto.monto())
                .set(DSL.field("saldo_resultante", BigDecimal.class), saldoResultante.monto())
                .set(DSL.field("referencia_tipo", String.class), referenciaTipo)
                .set(DSL.field("referencia_id", UUID.class), referenciaId)
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("fecha", OffsetDateTime.class), ahora)
                .set(DSL.field("registrado_por", UUID.class), registradoPor)
                .set(clave, claveIdempotencia)
                // El predicado repite el del indice parcial: sin el, PostgreSQL no lo elige como arbitro.
                .onConflict(DSL.field("fondo_id", UUID.class), clave)
                .where(clave.isNotNull())
                .doNothing()
                .returningResult(DSL.field("id", UUID.class))
                .fetchOptional(r -> r.value1());
    }

    /** El recargo por mora anotado por una transaccion de billetera, si lo hay (tableros, H1.S2.M4). */
    public Optional<RecargoAnotado> recargoAnotado(DSLContext dsl, UUID transaccionBilleteraId) {
        return dsl.select(DSL.field("fondo_id", UUID.class), DSL.field("monto", BigDecimal.class))
                .from(DSL.table(DSL.name("garantia", "movimiento_fondo")))
                .where(DSL.field("tipo", String.class).eq("RECARGO_MORA"))
                .and(DSL.field("referencia_tipo", String.class).eq("TRANSACCION_BILLETERA"))
                .and(DSL.field("referencia_id", UUID.class).eq(transaccionBilleteraId))
                .fetchOptional(r -> new RecargoAnotado(r.value1(), r.value2()));
    }

    public record RecargoAnotado(UUID fondoId, BigDecimal monto) {}

    /**
     * El recargo y su reverso llegan por dos temas y pueden procesarse a la vez. Sin esto, cada uno lee antes de que el
     * otro confirme, ninguno lo ve y el reverso se pierde. Se toma ANTES de leer y se suelta con la transaccion.
     */
    public void serializarPorTransaccion(DSLContext dsl, UUID transaccionOriginalId) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                "garantia:recargo-y-reverso:" + transaccionOriginalId);
    }

    /** R-GAR-19 · deja constancia del reverso que llego sin recargo. Repetido, no escribe nada. */
    public void guardarReversoSinRecargo(
            DSLContext dsl, UUID originalId, UUID reversoId, UUID correlationId, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.reverso_sin_recargo
                       (transaccion_original_id, transaccion_reverso_id, correlation_id, recibido_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::timestamptz)
                ON CONFLICT (transaccion_original_id) DO NOTHING
                """,
                originalId,
                reversoId,
                correlationId,
                ahora);
    }

    /** La transaccion espejo del reverso que ya habia llegado para esta original, si llego. */
    public Optional<UUID> reversoSinRecargo(DSLContext dsl, UUID originalId) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT transaccion_reverso_id FROM garantia.reverso_sin_recargo WHERE transaccion_original_id = ?",
                        originalId))
                .map(f -> f.get(0, UUID.class));
    }

    /** Mueve el saldo del fondo. La cabecera es cache; la verdad son los movimientos. */
    public boolean moverSaldo(DSLContext dsl, UUID fondoId, Dinero delta, Dinero cubiertoDelta, int versionLeida) {
        return dsl.update(DSL.table(DSL.name("garantia", "fondo_garantia")))
                        .set(
                                DSL.field("saldo_disponible", BigDecimal.class),
                                DSL.field("saldo_disponible", BigDecimal.class).plus(delta.monto()))
                        .set(
                                DSL.field("total_cubierto", BigDecimal.class),
                                DSL.field("total_cubierto", BigDecimal.class).plus(cubiertoDelta.monto()))
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(fondoId)
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    /** F3.S3.M3 · lo que el moroso devuelve al fondo: sube el saldo disponible y el total recuperado. */
    public boolean acreditarRecuperacion(DSLContext dsl, UUID fondoId, Dinero monto, int versionLeida) {
        return dsl.update(DSL.table(DSL.name("garantia", "fondo_garantia")))
                        .set(
                                DSL.field("saldo_disponible", BigDecimal.class),
                                DSL.field("saldo_disponible", BigDecimal.class).plus(monto.monto()))
                        .set(
                                DSL.field("total_recuperado", BigDecimal.class),
                                DSL.field("total_recuperado", BigDecimal.class).plus(monto.monto()))
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(fondoId)
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    /** Lo que cada participante aporto al fondo: la base del reparto al cerrarlo. */
    /**
     * F3.S3.M6 · cierra el fondo: la caja baja por lo devuelto, lo castigado queda registrado y el estado es CERRADO. Con
     * la version leida: nadie lo movio en el medio.
     */
    public boolean cerrar(DSLContext dsl, UUID fondoId, Dinero devuelto, Dinero castigado, int versionLeida) {
        return dsl.update(DSL.table(DSL.name("garantia", "fondo_garantia")))
                        .set(
                                DSL.field("saldo_disponible", BigDecimal.class),
                                DSL.field("saldo_disponible", BigDecimal.class).minus(devuelto.monto()))
                        .set(
                                DSL.field("total_castigado", BigDecimal.class),
                                DSL.field("total_castigado", BigDecimal.class).plus(castigado.monto()))
                        .set(DSL.field("estado", String.class), "CERRADO")
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(fondoId)
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    public record FondoActivo(UUID id, UUID grupoId, Moneda moneda) {}

    /** F3.S3.M7 · los fondos por grupo que siguen vivos: los unicos cuya solvencia se vigila. */
    public List<FondoActivo> activosPorGrupo(DSLContext dsl) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("moneda", String.class))
                .from(DSL.table(DSL.name("garantia", "fondo_garantia")))
                .where(DSL.field("ambito", String.class).eq("POR_GRUPO"))
                .and(DSL.field("estado", String.class).eq("ACTIVO"))
                .and(DSL.field("grupo_id", UUID.class).isNotNull())
                .orderBy(DSL.field("id"))
                .fetch(r -> new FondoActivo(r.value1(), r.value2(), Moneda.valueOf(r.value3())));
    }

    /** {@code true} si ese fondo ya tiene su aviso de alerta publicado desde el instante dado (uno por dia). */
    public boolean avisoDeAlertaDesde(DSLContext dsl, UUID fondoId, OffsetDateTime desde) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("garantia", "evento_dominio")))
                .where(DSL.field("tipo", String.class).eq("garantia.fondo_en_alerta"))
                .and(DSL.field("agregado_id", UUID.class).eq(fondoId))
                .and(DSL.field("ocurrido_en", OffsetDateTime.class).ge(desde)));
    }

    public List<Aportante> aportantes(DSLContext dsl, UUID fondoId, Moneda moneda) {
        return dsl.fetch(
                        """
                        SELECT m.referencia_id AS participante_id, SUM(m.monto) AS aportado
                          FROM garantia.movimiento_fondo m
                         WHERE m.fondo_id = ? AND m.tipo IN ('APORTE_PERIODICO', 'CONSTITUCION')
                         GROUP BY m.referencia_id
                         ORDER BY m.referencia_id
                        """,
                        fondoId)
                .map(f -> new Aportante(
                        f.get("participante_id", UUID.class), Dinero.de(f.get("aportado", BigDecimal.class), moneda)));
    }

    public UUID registrarDevolucion(
            DSLContext dsl,
            UUID fondoId,
            UUID participanteId,
            Dinero aportado,
            Dinero consumido,
            Dinero aDevolver,
            Dinero porRecargos,
            String estado,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "devolucion_fondo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("fondo_id", UUID.class), fondoId)
                .set(DSL.field("participante_id", UUID.class), participanteId)
                .set(DSL.field("monto_aportado", BigDecimal.class), aportado.monto())
                .set(DSL.field("monto_consumido", BigDecimal.class), consumido.monto())
                .set(DSL.field("monto_a_devolver", BigDecimal.class), aDevolver.monto())
                .set(
                        DSL.field("monto_por_recargos", BigDecimal.class),
                        porRecargos.esCero() ? null : porRecargos.monto())
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("fecha", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    private List<org.jooq.Field<?>> campos() {
        return List.of(
                DSL.field("id", UUID.class),
                DSL.field("grupo_id", UUID.class),
                DSL.field("moneda", String.class),
                DSL.field("saldo_disponible", BigDecimal.class),
                DSL.field("total_aportado", BigDecimal.class),
                DSL.field("total_cubierto", BigDecimal.class),
                DSL.field("estado", String.class),
                DSL.field("version", Integer.class));
    }

    private Fondo aFondo(org.jooq.Record f) {
        Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
        return new Fondo(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                moneda,
                Dinero.de(f.get("saldo_disponible", BigDecimal.class), moneda),
                Dinero.de(f.get("total_aportado", BigDecimal.class), moneda),
                Dinero.de(f.get("total_cubierto", BigDecimal.class), moneda),
                f.get("estado", String.class),
                f.get("version", Integer.class));
    }

    public record Fondo(
            UUID id,
            UUID grupoId,
            Moneda moneda,
            Dinero saldoDisponible,
            Dinero totalAportado,
            Dinero totalCubierto,
            String estado,
            int version) {}

    public record Aportante(UUID participanteId, Dinero aportado) {}
}
