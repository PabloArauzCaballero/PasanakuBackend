package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Linea;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Operacion;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Situacion;
import bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Los asientos del mayor para que un operador los lea (CU-24). Solo {@code SELECT}: el mayor es append-only y nada de aca lo
 * escribe. La unica escritura es el rastro de la lectura (regla 90.2.7).
 */
@Component
public class LibroDeAsientosRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /** Lo contrario de lo que exige la base: menos de dos lineas, dos monedas, o debe distinto de haber. */
    private static final String NO_CUADRA =
            """
            (SELECT count(*) < 2 OR count(DISTINCT mc.moneda) > 1
                    OR COALESCE(sum(mc.debe), 0) <> COALESCE(sum(mc.haber), 0)
               FROM nucleo_financiero.movimiento_contable mc WHERE mc.asiento_id = a.id)
            """;

    /**
     * El movimiento de billetera de un asiento: el que nacio enlazado a el y, si no hay, el que el asiento nombra como origen
     * (los que llegan por evento). Un contra-asiento enlazado muestra el reverso, no la operacion original.
     */
    private static final String MOVIMIENTO_DEL_ASIENTO =
            """
            LATERAL (SELECT t.id, t.tipo, t.origen_id FROM nucleo_financiero.transaccion_billetera t
                      WHERE t.asiento_contable_id = a.id OR t.id = a.origen_id
                      ORDER BY (t.asiento_contable_id IS NOT DISTINCT FROM a.id) DESC, t.secuencia LIMIT 1) op
            """;

    /** Una pagina por {@code numero} descendente: es unico, asi que dos paginas no repiten ni saltean. */
    public List<AsientoDelLibro> asientos(DSLContext dsl, Filtro f, int limite) {
        var numero = DSL.field("a.numero", Long.class);
        Condition condicion = DSL.noCondition();
        if (f.origenTipo().isPresent()) {
            condicion = condicion.and(
                    DSL.field("a.origen_tipo", String.class).eq(f.origenTipo().get()));
        }
        if (f.origenId().isPresent()) {
            condicion = condicion.and(
                    DSL.field("a.origen_id", UUID.class).eq(f.origenId().get()));
        }
        if (f.desde().isPresent()) {
            condicion = condicion.and(
                    DSL.field("a.fecha", OffsetDateTime.class).ge(f.desde().get()));
        }
        if (f.antesDe().isPresent()) {
            condicion = condicion.and(
                    DSL.field("a.fecha", OffsetDateTime.class).lt(f.antesDe().get()));
        }
        if (f.cuentaCodigo().isPresent()) {
            condicion = condicion.and(DSL.exists(DSL.selectOne()
                    .from(DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m"))
                    .join(DSL.table(DSL.name(ESQUEMA, "cuenta_contable")).as("c"))
                    .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_id", UUID.class)))
                    .where(DSL.field("m.asiento_id", UUID.class).eq(DSL.field("a.id", UUID.class)))
                    .and(DSL.field("c.codigo", String.class).eq(f.cuentaCodigo().get()))));
        }
        if (f.moneda().isPresent()) {
            condicion = condicion.and(
                    """
                    EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_contable mm
                             WHERE mm.asiento_id = a.id AND mm.moneda = ?)
                    """,
                    f.moneda().get());
        }
        if (f.situacion().isPresent()) {
            condicion = condicion.and(en(f.situacion().get()));
        }
        if (f.tipoDeMovimiento().isPresent()) {
            condicion = condicion.and("op.tipo = ?", f.tipoDeMovimiento().get());
        }
        if (f.soloLosQueNoCuadran()) {
            condicion = condicion.and(NO_CUADRA);
        }
        if (f.antesDeNumero().isPresent()) {
            condicion = condicion.and(numero.lt(f.antesDeNumero().get()));
        }
        return leer(dsl, condicion, limite);
    }

    public List<AsientoDelLibro> porIds(DSLContext dsl, Collection<UUID> ids) {
        return leer(dsl, DSL.field("a.id", UUID.class).in(ids), ids.size());
    }

    public Optional<AsientoDelLibro> asiento(DSLContext dsl, UUID id) {
        return leer(dsl, DSL.field("a.id", UUID.class).eq(id), 1).stream().findFirst();
    }

    private static String en(Situacion situacion) {
        String corregido =
                "EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable rr WHERE rr.asiento_reversa_id = a.id)";
        return switch (situacion) {
            case REVERSA -> "a.asiento_reversa_id IS NOT NULL";
            case REVERSADO -> "a.asiento_reversa_id IS NULL AND " + corregido;
            case VIGENTE -> "a.asiento_reversa_id IS NULL AND NOT " + corregido;
        };
    }

    private static List<AsientoDelLibro> leer(DSLContext dsl, Condition condicion, int limite) {
        return dsl.select(
                        DSL.field("a.id", UUID.class).as("id"),
                        DSL.field("a.numero", Long.class).as("numero"),
                        DSL.field("a.fecha", OffsetDateTime.class).as("fecha"),
                        DSL.field("a.glosa", String.class).as("glosa"),
                        DSL.field("a.origen_tipo", String.class).as("origen_tipo"),
                        DSL.field("a.origen_id", UUID.class).as("origen_id"),
                        DSL.field("a.grupo_id", UUID.class).as("grupo_id"),
                        DSL.field("a.estado", String.class).as("estado"),
                        DSL.field("a.asiento_reversa_id", UUID.class).as("reversa_de"),
                        DSL.field(
                                        "(SELECT r.id FROM nucleo_financiero.asiento_contable r"
                                                + " WHERE r.asiento_reversa_id = a.id LIMIT 1)",
                                        UUID.class)
                                .as("reversado_por"),
                        DSL.field("op.id", UUID.class).as("transaccion_id"),
                        DSL.field("op.tipo", String.class).as("tipo_de_movimiento"),
                        DSL.field("op.origen_id", UUID.class).as("operacion_id"))
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a"))
                .leftJoin(DSL.table(MOVIMIENTO_DEL_ASIENTO))
                .on(DSL.trueCondition())
                .where(condicion)
                .orderBy(DSL.field("a.numero", Long.class).desc())
                .limit(limite)
                .fetch(f -> new AsientoDelLibro(
                        f.get("id", UUID.class),
                        f.get("numero", Long.class),
                        f.get("fecha", OffsetDateTime.class),
                        f.get("glosa", String.class),
                        f.get("origen_tipo", String.class),
                        f.get("origen_id", UUID.class),
                        Optional.ofNullable(f.get("grupo_id", UUID.class)),
                        f.get("estado", String.class),
                        Optional.ofNullable(f.get("reversa_de", UUID.class)),
                        Optional.ofNullable(f.get("reversado_por", UUID.class)),
                        operacion(
                                f.get("origen_tipo", String.class),
                                f.get("origen_id", UUID.class),
                                f.get("transaccion_id", UUID.class),
                                f.get("tipo_de_movimiento", String.class),
                                f.get("operacion_id", UUID.class))));
    }

    /** Vacia si el asiento no nacio de una operacion que se pueda abrir (cobertura, comision, ajuste): no se inventa una. */
    private static Optional<Operacion> operacion(
            String origenTipo, UUID origenId, UUID transaccionId, String tipo, UUID operacionId) {
        if (transaccionId != null) {
            var clase = ClaseDeOperacion.delMovimiento(tipo);
            return Optional.of(new Operacion(
                    clase,
                    clase == ClaseDeOperacion.MOVIMIENTO ? transaccionId : operacionId,
                    Optional.of(transaccionId),
                    Optional.of(tipo)));
        }
        return "ENTREGA".equals(origenTipo)
                ? Optional.of(new Operacion(ClaseDeOperacion.ENTREGA, origenId, Optional.empty(), Optional.empty()))
                : Optional.empty();
    }

    /** Las lineas de esos asientos, en una sola consulta; el debe antes que el haber. */
    public Map<UUID, List<Linea>> lineasDe(DSLContext dsl, Collection<UUID> asientos) {
        var asiento = DSL.field("m.asiento_id", UUID.class);
        return dsl.select(
                        asiento.as("asiento"),
                        DSL.field("c.codigo", String.class).as("codigo"),
                        DSL.field("c.nombre", String.class).as("nombre"),
                        DSL.field("m.debe", BigDecimal.class).as("debe"),
                        DSL.field("m.haber", BigDecimal.class).as("haber"),
                        DSL.field("m.moneda", String.class).as("moneda"),
                        DSL.field("m.auxiliar_id", UUID.class).as("auxiliar"))
                .from(DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m"))
                .join(DSL.table(DSL.name(ESQUEMA, "cuenta_contable")).as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_id", UUID.class)))
                .where(asiento.in(asientos))
                .orderBy(
                        DSL.field("m.debe", BigDecimal.class).desc(),
                        DSL.field("c.codigo", String.class),
                        DSL.field("m.id", UUID.class))
                .fetchGroups(
                        r -> r.get("asiento", UUID.class),
                        r -> new Linea(
                                r.get("codigo", String.class),
                                r.get("nombre", String.class),
                                r.get("debe", BigDecimal.class),
                                r.get("haber", BigDecimal.class),
                                r.get("moneda", String.class).strip(),
                                Optional.ofNullable(r.get("auxiliar", UUID.class))));
    }

    /** El numero con el que contabilidad nombra a cada uno de esos asientos. */
    public Map<UUID, Long> numerosDe(DSLContext dsl, Collection<UUID> asientos) {
        return dsl.select(DSL.field("a.id", UUID.class), DSL.field("a.numero", Long.class))
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a"))
                .where(DSL.field("a.id", UUID.class).in(asientos))
                .fetchMap(r -> r.value1(), r -> r.value2());
    }

    /** Las personas cuya plata movieron esas operaciones de billetera: a quien se le deja el rastro de la lectura. */
    public List<UUID> personasDe(DSLContext dsl, Collection<UUID> operaciones) {
        return dsl.selectDistinct(DSL.field("c.usuario_id", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "movimiento_billetera")).as("m"))
                .join(DSL.table(DSL.name(ESQUEMA, "cuenta_billetera")).as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("m.cuenta_billetera_id", UUID.class)))
                .where(DSL.field("m.transaccion_id", UUID.class).in(operaciones))
                .and(DSL.field("c.usuario_id", UUID.class).isNotNull())
                .fetch(0, UUID.class);
    }

    /** Quien leyo o exporto, de quien, cuando, desde donde y cuantos asientos. Nunca los importes. */
    public void registrarLectura(
            DSLContext dsl,
            UUID consultor,
            Collection<UUID> afectados,
            Rastro rastro,
            int cantidad,
            String ip,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.registro_acceso_datos
                    (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion, cantidad_registros,
                     ip_origen, fecha_hora)
                SELECT ?::uuid, afectado, 'HISTORIAL_PAGOS', ?, ?, ?::int, ?::inet, ?::timestamptz
                  FROM unnest(?::uuid[]) AS afectado
                """,
                consultor,
                rastro.exportacion() ? "EXPORTACION" : "LECTURA",
                rastro.motivo(),
                cantidad,
                ip,
                ahora,
                afectados.toArray(UUID[]::new));
    }

    public record Rastro(String motivo, boolean exportacion) {
        public static Rastro lectura(String motivo) {
            return new Rastro(motivo, false);
        }
    }

    /** {@code desde} inclusive y {@code antesDe} exclusive, ya en instantes. */
    public record Filtro(
            Optional<String> origenTipo,
            Optional<UUID> origenId,
            Optional<OffsetDateTime> desde,
            Optional<OffsetDateTime> antesDe,
            Optional<String> cuentaCodigo,
            Optional<String> moneda,
            Optional<Situacion> situacion,
            Optional<String> tipoDeMovimiento,
            boolean soloLosQueNoCuadran,
            Optional<Long> antesDeNumero) {}
}
