package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo.Asiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo.Conteo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo.PorMoneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Los asientos del mayor de un grupo en un periodo, para que {@code transparencia} los selle sin que nadie se los mande
 * (F4.L5.M52, regla 98.1.1). Un hecho por asiento NO borrador, con el debe y el haber de cada moneda por separado
 * (regla 91.1.2). Solo lectura: el mayor lo escribe este servicio y nadie mas (invariante 12).
 *
 * <p>El intervalo es {@code [desde, hasta)}: un asiento en el borde superior pertenece al periodo siguiente, asi dos
 * periodos contiguos nunca sellan el mismo asiento dos veces.
 */
@Component
public class HechosDelGrupoRepositorio {

    private static final String ESQUEMA = "nucleo_financiero";

    /**
     * Los origenes que {@code registro_sellado} sabe guardar ({@code ck_registro_sellado_tipo_entidad}: ACUERDO, COBERTURA,
     * ENTREGA, PAGO, SANCION) y que ademas son origen de un asiento. Un asiento de otro origen (AJUSTE, COMISION, BILLETERA,
     * ...) no es un hecho sellable hoy: entra cuando negocio decida ampliar ese catalogo, no antes (regla 97.5.2).
     */
    public static final List<String> ORIGENES_SELLABLES = List.of("COBERTURA", "ENTREGA", "PAGO");

    /** Cuando ocurrio el primer hecho sellable del grupo; vacio si el mayor todavia no tiene ninguno. */
    public Optional<OffsetDateTime> primero(DSLContext dsl, UUID grupoId) {
        var primera = DSL.min(DSL.field("fecha", OffsetDateTime.class)).as("primera");
        return dsl.select(primera)
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("estado", String.class).ne("BORRADOR"))
                .and(DSL.field("origen_tipo", String.class).in(ORIGENES_SELLABLES))
                .fetchOptional(primera);
    }

    /** Cuantos hechos sellables tiene cada grupo antes de {@code antesDe}, por grupo y de a paginas. */
    public List<Conteo> porGrupo(DSLContext dsl, OffsetDateTime antesDe, Optional<UUID> despuesDe, int limite) {
        var grupo = DSL.field("grupo_id", UUID.class);
        var cuantos = DSL.count().as("cuantos");
        return dsl.select(grupo, cuantos)
                .from(DSL.table(DSL.name(ESQUEMA, "asiento_contable")))
                .where(grupo.isNotNull())
                .and(despuesDe.map(grupo::gt).orElse(DSL.noCondition()))
                .and(DSL.field("estado", String.class).ne("BORRADOR"))
                .and(DSL.field("origen_tipo", String.class).in(ORIGENES_SELLABLES))
                .and(DSL.field("fecha", OffsetDateTime.class).lt(antesDe))
                .groupBy(grupo)
                .orderBy(grupo)
                .limit(limite)
                .fetch(f -> new Conteo(f.get(grupo), f.get(cuantos)));
    }

    public List<Asiento> deLosAsientos(DSLContext dsl, UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        var a = DSL.table(DSL.name(ESQUEMA, "asiento_contable")).as("a");
        var m = DSL.table(DSL.name(ESQUEMA, "movimiento_contable")).as("m");
        var filas = dsl.select(
                        DSL.field("a.id", UUID.class).as("id"),
                        DSL.field("a.numero", Long.class).as("numero"),
                        DSL.field("a.fecha", OffsetDateTime.class).as("fecha"),
                        DSL.field("a.origen_tipo", String.class).as("origen_tipo"),
                        DSL.field("a.origen_id", UUID.class).as("origen_id"),
                        DSL.field("a.estado", String.class).as("estado"),
                        DSL.field("m.moneda", String.class).as("moneda"),
                        DSL.sum(DSL.field("m.debe", BigDecimal.class)).as("debe"),
                        DSL.sum(DSL.field("m.haber", BigDecimal.class)).as("haber"))
                .from(a)
                .join(m)
                .on(DSL.field("m.asiento_id", UUID.class).eq(DSL.field("a.id", UUID.class)))
                .where(DSL.field("a.grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("a.estado", String.class).ne("BORRADOR"))
                .and(DSL.field("a.origen_tipo", String.class).in(ORIGENES_SELLABLES))
                .and(DSL.field("a.fecha", OffsetDateTime.class).ge(desde))
                .and(DSL.field("a.fecha", OffsetDateTime.class).lt(hasta))
                .groupBy(
                        DSL.field("a.id"),
                        DSL.field("a.numero"),
                        DSL.field("a.fecha"),
                        DSL.field("a.origen_tipo"),
                        DSL.field("a.origen_id"),
                        DSL.field("a.estado"),
                        DSL.field("m.moneda"))
                .orderBy(DSL.field("a.numero"), DSL.field("m.moneda"))
                .fetch();
        Map<UUID, Asiento> porAsiento = new LinkedHashMap<>();
        for (var f : filas) {
            var id = f.get("id", UUID.class);
            var asiento = porAsiento.computeIfAbsent(
                    id,
                    k -> new Asiento(
                            id,
                            f.get("numero", Long.class),
                            f.get("fecha", OffsetDateTime.class),
                            f.get("origen_tipo", String.class),
                            f.get("origen_id", UUID.class),
                            f.get("estado", String.class),
                            new ArrayList<>()));
            asiento.porMoneda()
                    .add(new PorMoneda(
                            f.get("moneda", String.class).strip(),
                            f.get("debe", BigDecimal.class),
                            f.get("haber", BigDecimal.class)));
        }
        return List.copyOf(porAsiento.values());
    }
}
