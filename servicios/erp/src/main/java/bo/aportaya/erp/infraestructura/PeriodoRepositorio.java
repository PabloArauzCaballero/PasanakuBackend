package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code ejercicio_fiscal}, {@code periodo_contable} y {@code cierre_periodo_contable}.
 *
 * <p>**En un periodo cerrado no se asienta nada** (R-CTB-01, lo verifica
 * {@code tg_asiento_periodo_abierto}). Es lo que hace que un balance publicado siga
 * siendo el mismo dentro de un año: sin esa puerta, cualquiera podria agregar un asiento
 * viejo y cambiar un estado financiero que ya se entrego.
 */
@Component
public class PeriodoRepositorio {

    public UUID abrirEjercicio(DSLContext dsl, int anio, LocalDate desde, LocalDate hasta) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "ejercicio_fiscal")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("anio", Short.class), (short) anio)
                .set(DSL.field("fecha_inicio", LocalDate.class), desde)
                .set(DSL.field("fecha_fin", LocalDate.class), hasta)
                .set(DSL.field("estado", String.class), "ABIERTO")
                .execute();
        return id;
    }

    public Optional<Ejercicio> ejercicio(DSLContext dsl, int anio) {
        return dsl.select(
                        DSL.field("id", UUID.class), DSL.field("anio", Short.class), DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("erp", "ejercicio_fiscal")))
                .where(DSL.field("anio", Short.class).eq((short) anio))
                .fetchOptional(f -> new Ejercicio(
                        f.get("id", UUID.class), f.get("anio", Short.class).intValue(), f.get("estado", String.class)));
    }

    public UUID abrirPeriodo(DSLContext dsl, UUID ejercicioId, int mes, LocalDate desde, LocalDate hasta) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("erp", "periodo_contable")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("ejercicio_fiscal_id", UUID.class), ejercicioId)
                .set(DSL.field("mes", Short.class), (short) mes)
                .set(DSL.field("fecha_inicio", LocalDate.class), desde)
                .set(DSL.field("fecha_fin", LocalDate.class), hasta)
                .set(DSL.field("estado", String.class), "ABIERTO")
                .execute();
        return id;
    }

    public Optional<Periodo> periodo(DSLContext dsl, UUID ejercicioId, int mes) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("ejercicio_fiscal_id", UUID.class),
                        DSL.field("mes", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("ejercicio_fiscal_id", UUID.class)
                        .eq(ejercicioId)
                        .and(DSL.field("mes", Short.class).eq((short) mes)))
                .fetchOptional(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /** Si el mes esta cerrado, tomandolo hasta el fin de la transaccion: nadie lo cierra mientras tanto. */
    public Optional<Boolean> tomarYVerSiCerro(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(f -> "CERRADO".equals(f.value1()));
    }

    public Optional<Periodo> periodoPorId(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("ejercicio_fiscal_id", UUID.class),
                        DSL.field("mes", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /**
     * El periodo sin cerrar mas antiguo del ejercicio (abierto o en cierre).
     *
     * <p>Es lo que sostiene que los periodos se cierren en orden: cerrar marzo con
     * febrero abierto dejaria a marzo incluyendo asientos que febrero todavia puede
     * recibir, y el balance de marzo cambiaria despues de publicado.
     */
    public Optional<Periodo> primerPeriodoSinCerrar(DSLContext dsl, UUID ejercicioId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("ejercicio_fiscal_id", UUID.class),
                        DSL.field("mes", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("ejercicio_fiscal_id", UUID.class)
                        .eq(ejercicioId)
                        .and(DSL.field("estado", String.class).ne("CERRADO")))
                .orderBy(DSL.field("mes").asc())
                .limit(1)
                .fetchOptional(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /** El primer mes abierto que termina en esa fecha o despues: ahi entra lo que cae en uno cerrado. */
    public Optional<Periodo> primerAbiertoDesde(DSLContext dsl, LocalDate fecha) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT id, ejercicio_fiscal_id, mes, estado, fecha_inicio, fecha_fin FROM erp.periodo_contable
                 WHERE estado = 'ABIERTO' AND fecha_fin >= ?::date ORDER BY fecha_inicio, id LIMIT 1
                """,
                        fecha))
                .map(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /** El periodo que contiene una fecha: es lo que dice si esa fecha admite asientos. */
    public Optional<Periodo> periodoDeLaFecha(DSLContext dsl, LocalDate fecha) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("ejercicio_fiscal_id", UUID.class),
                        DSL.field("mes", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("fecha_inicio", LocalDate.class)
                        .le(fecha)
                        .and(DSL.field("fecha_fin", LocalDate.class).ge(fecha)))
                .fetchOptional(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /**
     * Ejercicios del mas reciente al mas antiguo (backoffice carril A · H4). El anio es unico por
     * ejercicio, asi que alcanza como cursor: no hay dos ejercicios que empaten.
     */
    public List<EjercicioConFechas> ejercicios(DSLContext dsl, Optional<Integer> antesDeAnio, int limite) {
        var anio = DSL.field("anio", Short.class);
        var condicion = antesDeAnio.map(a -> anio.lt(a.shortValue())).orElse(DSL.noCondition());
        return dsl.select(
                        anio,
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "ejercicio_fiscal")))
                .where(condicion)
                .orderBy(anio.desc())
                .limit(limite)
                .fetch(f -> new EjercicioConFechas(
                        f.get("id", UUID.class),
                        f.get(anio).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    /** Los periodos de varios ejercicios en UNA consulta (sin N+1), por ejercicio y mes. */
    public List<Periodo> periodosDe(DSLContext dsl, List<UUID> ejercicioIds) {
        if (ejercicioIds.isEmpty()) {
            return List.of();
        }
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("ejercicio_fiscal_id", UUID.class),
                        DSL.field("mes", Short.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha_inicio", LocalDate.class),
                        DSL.field("fecha_fin", LocalDate.class))
                .from(DSL.table(DSL.name("erp", "periodo_contable")))
                .where(DSL.field("ejercicio_fiscal_id", UUID.class).in(ejercicioIds))
                .orderBy(DSL.field("ejercicio_fiscal_id"), DSL.field("mes"))
                .fetch(f -> new Periodo(
                        f.get("id", UUID.class),
                        f.get("ejercicio_fiscal_id", UUID.class),
                        f.get("mes", Short.class).intValue(),
                        f.get("estado", String.class),
                        f.get("fecha_inicio", LocalDate.class),
                        f.get("fecha_fin", LocalDate.class)));
    }

    public Optional<Integer> anioDelEjercicio(DSLContext dsl, UUID ejercicioId) {
        return dsl.select(DSL.field("anio", Short.class))
                .from(DSL.table(DSL.name("erp", "ejercicio_fiscal")))
                .where(DSL.field("id", UUID.class).eq(ejercicioId))
                .fetchOptional(f -> f.value1().intValue());
    }

    public record EjercicioConFechas(UUID id, int anio, String estado, LocalDate desde, LocalDate hasta) {}

    public record Ejercicio(UUID id, int anio, String estado) {}

    public record Periodo(UUID id, UUID ejercicioId, int mes, String estado, LocalDate desde, LocalDate hasta) {}

    /**
     * Debe y haber del periodo. Salen del libro de {@code nucleo-financiero}, que los entrega por contrato
     * ({@code LibroContable}, H4.S5.M1): este servicio no suma la base ajena (regla 98.1.1).
     */
    public record Totales(BigDecimal debe, BigDecimal haber) {}
}
