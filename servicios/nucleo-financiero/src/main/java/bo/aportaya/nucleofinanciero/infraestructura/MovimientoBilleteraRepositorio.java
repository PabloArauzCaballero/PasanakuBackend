package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Lectura ordenada del libro append-only, siempre bajo el contexto RLS del titular. */
@Component
public class MovimientoBilleteraRepositorio {

    /** Del mas nuevo al mas viejo, dentro de {@code [desde, hasta)} y despues de {@code antesDe}, si vienen. */
    public List<Movimiento> recientes(DSLContext dsl, UUID cuentaId, Moneda moneda, int limite, Recorte recorte) {
        var id = DSL.field("id", UUID.class);
        return dsl.select(
                        id,
                        DSL.field("sentido", String.class),
                        DSL.field("monto", BigDecimal.class),
                        DSL.field("saldo_disponible_posterior", BigDecimal.class),
                        DSL.field("saldo_retenido_posterior", BigDecimal.class),
                        DSL.field("glosa", String.class),
                        DSL.field("registrado_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                .where(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(condicion(cuentaId, recorte))
                .orderBy(DSL.field("registrado_en", OffsetDateTime.class).desc(), id.desc())
                .limit(limite)
                .fetch(fila -> new Movimiento(
                        fila.get(id),
                        fila.get("sentido", String.class),
                        Dinero.de(fila.get("monto", BigDecimal.class), moneda),
                        Dinero.de(fila.get("saldo_disponible_posterior", BigDecimal.class), moneda),
                        Dinero.de(fila.get("saldo_retenido_posterior", BigDecimal.class), moneda),
                        fila.get("glosa", String.class),
                        fila.get("registrado_en", OffsetDateTime.class)));
    }

    /**
     * El tipo de la transaccion de cada renglon, para decir que fue. Va como sistema porque la transaccion de una
     * transferencia tambien es de la otra persona; solo se piden renglones que el titular ya pudo leer.
     */
    public Map<UUID, String> tiposDe(DSLContext dsl, List<UUID> movimientoIds) {
        if (movimientoIds.isEmpty()) {
            return Map.of();
        }
        return Datos.comoSistema(dsl, () -> dsl.select(
                        DSL.field(DSL.name("m", "id"), UUID.class), DSL.field(DSL.name("t", "tipo"), String.class))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera"))
                        .as("m"))
                .join(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera"))
                        .as("t"))
                .on(DSL.field(DSL.name("t", "id"), UUID.class)
                        .eq(DSL.field(DSL.name("m", "transaccion_id"), UUID.class)))
                .where(DSL.field(DSL.name("m", "id"), UUID.class).in(movimientoIds))
                .fetchMap(f -> f.value1(), f -> f.value2()));
    }

    private static Condition condicion(UUID cuentaId, Recorte recorte) {
        var registrado = DSL.field("registrado_en", OffsetDateTime.class);
        Condition c = DSL.noCondition();
        if (recorte.desde() != null) {
            c = c.and(registrado.ge(recorte.desde()));
        }
        if (recorte.hasta() != null) {
            c = c.and(registrado.lt(recorte.hasta()));
        }
        if (recorte.antesDe() != null) {
            // El cursor solo vale dentro de la misma cuenta: el de otra no devuelve nada.
            // SQL-SEGURO: literal de texto, `?` con bind real.
            c = c.and(DSL.condition(
                    "(registrado_en, id) < (SELECT m.registrado_en, m.id FROM nucleo_financiero.movimiento_billetera m"
                            + " WHERE m.id = ? AND m.cuenta_billetera_id = ?)",
                    recorte.antesDe(),
                    cuentaId));
        }
        return c;
    }

    /** Los tres son opcionales: {@code null} no recorta. */
    public record Recorte(OffsetDateTime desde, OffsetDateTime hasta, UUID antesDe) {
        public static final Recorte NINGUNO = new Recorte(null, null, null);
    }

    public record Movimiento(
            UUID id,
            String sentido,
            Dinero monto,
            Dinero saldoDisponiblePosterior,
            Dinero saldoRetenidoPosterior,
            String glosa,
            OffsetDateTime registradoEn) {}

    /** Lo acreditado a esa cuenta en esa transaccion (cero si no la toca): para responder el reintento igual. */
    public bo.aportaya.plataforma.dominio.Dinero montoAcreditadoA(
            DSLContext dsl, UUID transaccionId, UUID cuentaId, bo.aportaya.plataforma.dominio.Moneda moneda) {
        java.math.BigDecimal total = bo.aportaya.plataforma.datos.Datos.comoSistema(dsl, () -> dsl.select(DSL.coalesce(
                        DSL.sum(DSL.field("monto", java.math.BigDecimal.class)), java.math.BigDecimal.ZERO))
                .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                .where(DSL.field("transaccion_id", UUID.class).eq(transaccionId))
                .and(DSL.field("cuenta_billetera_id", UUID.class).eq(cuentaId))
                .and(DSL.field("sentido", String.class).eq("CREDITO"))
                .fetchOne(0, java.math.BigDecimal.class));
        return bo.aportaya.plataforma.dominio.Dinero.de(total, moneda);
    }
}
