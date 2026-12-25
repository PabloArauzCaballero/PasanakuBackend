package bo.aportaya.nucleofinanciero.infraestructura;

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

    /** Una pagina por {@code numero} descendente: es unico, asi que dos paginas no repiten ni saltean. */
    public List<Asiento> asientos(DSLContext dsl, Filtro f, int limite) {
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
        if (f.antesDeNumero().isPresent()) {
            condicion = condicion.and(numero.lt(f.antesDeNumero().get()));
        }
        return leer(dsl, condicion, limite);
    }

    public Optional<Asiento> asiento(DSLContext dsl, UUID id) {
        return leer(dsl, DSL.field("a.id", UUID.class).eq(id), 1).stream().findFirst();
    }

    private static List<Asiento> leer(DSLContext dsl, Condition condicion, int limite) {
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
                                .as("reversado_por"))
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a"))
                .where(condicion)
                .orderBy(DSL.field("a.numero", Long.class).desc())
                .limit(limite)
                .fetch(f -> new Asiento(
                        f.get("id", UUID.class),
                        f.get("numero", Long.class),
                        f.get("fecha", OffsetDateTime.class),
                        f.get("glosa", String.class),
                        f.get("origen_tipo", String.class),
                        f.get("origen_id", UUID.class),
                        Optional.ofNullable(f.get("grupo_id", UUID.class)),
                        f.get("estado", String.class),
                        Optional.ofNullable(f.get("reversa_de", UUID.class)),
                        Optional.ofNullable(f.get("reversado_por", UUID.class))));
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
                        DSL.field("m.moneda", String.class).as("moneda"))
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
                                r.get("moneda", String.class).strip()));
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

    /** Quien leyo, de quien, cuando, desde donde y cuantos asientos. Nunca los importes. */
    public void registrarLectura(
            DSLContext dsl,
            UUID consultor,
            Collection<UUID> afectados,
            String motivo,
            int cantidad,
            String ip,
            OffsetDateTime ahora) {
        for (UUID afectado : afectados) {
            dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                    .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                    .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                    .set(DSL.field(DSL.name("tipo_dato"), String.class), "HISTORIAL_PAGOS")
                    .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                    .set(DSL.field(DSL.name("justificacion"), String.class), motivo)
                    .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), cantidad)
                    .set(
                            DSL.field(DSL.name("ip_origen"), String.class),
                            DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                    .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                    .execute();
        }
    }

    /** {@code desde} inclusive y {@code antesDe} exclusive, ya en instantes. */
    public record Filtro(
            Optional<String> origenTipo,
            Optional<UUID> origenId,
            Optional<OffsetDateTime> desde,
            Optional<OffsetDateTime> antesDe,
            Optional<String> cuentaCodigo,
            Optional<Long> antesDeNumero) {}

    public record Asiento(
            UUID id,
            long numero,
            OffsetDateTime fecha,
            String glosa,
            String origenTipo,
            UUID origenId,
            Optional<UUID> grupoId,
            String estado,
            Optional<UUID> reversaDe,
            Optional<UUID> reversadoPor) {}

    public record Linea(String codigo, String nombre, BigDecimal debe, BigDecimal haber, String moneda) {}
}
