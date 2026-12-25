package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * La bandeja de retiros para operacion sobre {@code orden_retiro}: solo lectura.
 *
 * <p>Cursor por {@code (solicitada_en, id)}, como la de recargas: el desempate por id hace estable el orden y una orden nueva no
 * corre a las demas. Lo que esta en curso va del mas viejo al mas nuevo, para que lo trabado quede arriba.
 */
@Component
public class BandejaDeRetirosRepositorio {

    private static final Table<?> ORDEN = DSL.table(DSL.name("nucleo_financiero", "orden_retiro"));
    private static final Field<UUID> ID = DSL.field("id", UUID.class);
    private static final Field<String> ESTADO = DSL.field("estado", String.class);
    private static final Field<OffsetDateTime> SOLICITADA = DSL.field("solicitada_en", OffsetDateTime.class);

    /** {@code estados} ya viene de una lista cerrada; {@code antesDe} es la antiguedad pedida. */
    public record Filtro(Collection<String> estados, Optional<OffsetDateTime> antesDe, boolean delMasViejo) {}

    public record Cursor(OffsetDateTime fecha, UUID id) {}

    public List<Fila> listar(DSLContext dsl, Filtro filtro, Optional<Cursor> despuesDe, int limite) {
        Condition condicion = ESTADO.in(filtro.estados());
        if (filtro.antesDe().isPresent()) {
            condicion = condicion.and(SOLICITADA.le(filtro.antesDe().get()));
        }
        if (despuesDe.isPresent()) {
            var fila = DSL.row(SOLICITADA, ID);
            var ultima = DSL.row(despuesDe.get().fecha(), despuesDe.get().id());
            condicion = condicion.and(filtro.delMasViejo() ? fila.gt(ultima) : fila.lt(ultima));
        }
        return dsl.select(
                        ID,
                        DSL.field("cuenta_billetera_id", UUID.class),
                        ESTADO,
                        DSL.field("monto_solicitado", BigDecimal.class),
                        DSL.field("costo_retiro", BigDecimal.class),
                        DSL.field("monto_neto", BigDecimal.class),
                        DSL.field("moneda", String.class),
                        DSL.field("motivo_retencion", String.class),
                        SOLICITADA,
                        DSL.field("pagada_en", OffsetDateTime.class))
                .from(ORDEN)
                .where(condicion)
                .orderBy(
                        filtro.delMasViejo() ? SOLICITADA.asc() : SOLICITADA.desc(),
                        filtro.delMasViejo() ? ID.asc() : ID.desc())
                .limit(limite)
                .fetch(BandejaDeRetirosRepositorio::fila);
    }

    /** Cuantos siguen en curso y se pidieron antes de ese momento, en toda la base y no en la pagina. */
    public int enCursoDesdeAntesDe(DSLContext dsl, Collection<String> enCurso, OffsetDateTime momento) {
        return dsl.fetchCount(ORDEN, ESTADO.in(enCurso).and(SOLICITADA.le(momento)));
    }

    private static Fila fila(Record r) {
        Moneda moneda = Moneda.valueOf(r.get("moneda", String.class).trim());
        return new Fila(
                r.get(ID),
                r.get("cuenta_billetera_id", UUID.class),
                r.get(ESTADO),
                Dinero.de(r.get("monto_solicitado", BigDecimal.class), moneda),
                Dinero.de(r.get("costo_retiro", BigDecimal.class), moneda),
                Dinero.de(r.get("monto_neto", BigDecimal.class), moneda),
                Optional.ofNullable(r.get("motivo_retencion", String.class)),
                r.get(SOLICITADA),
                Optional.ofNullable(r.get("pagada_en", OffsetDateTime.class)));
    }

    public record Fila(
            UUID id,
            UUID cuentaId,
            String estado,
            Dinero solicitado,
            Dinero costo,
            Dinero neto,
            Optional<String> alerta,
            OffsetDateTime solicitadaEn,
            Optional<OffsetDateTime> pagadaEn) {}
}
