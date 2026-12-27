package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Las ordenes de retiro que todavia no terminaron, de la mas vieja a la mas nueva. */
@Component
public class ColaDeRetirosRepositorio {

    /**
     * Una tanda despues del cursor. Se recorren todas: con un tope fijo, las que el proveedor tarda en contestar taparian
     * para siempre a las que llegaron despues.
     *
     * @param conNegocios los de los negocios tienen su propia bandera (CU-149): apagada no se manda ninguno, pero al que ya esta en el banco
     *     se le sigue leyendo la respuesta, sin volver a mandarlo.
     * @param negociosDesde el de un negocio pedido antes, o todos si no hay fecha, sale solo cuando Tesoreria lo libero.
     */
    public List<Pendiente> pendientes(
            DSLContext dsl,
            Optional<Pendiente> despuesDe,
            int limite,
            boolean conNegocios,
            Optional<OffsetDateTime> negociosDesde) {
        var solicitada = DSL.field("o.solicitada_en", OffsetDateTime.class);
        var id = DSL.field("o.id", UUID.class);
        var deNegocio = DSL.field(DSL.field("c.tipo", String.class).eq("SOCIO_COMERCIAL"));
        var condicion = DSL.field("o.estado", String.class)
                .in("AUTORIZADA", "EN_PROCESO")
                .and(DSL.field("c.tipo", String.class)
                        .eq("USUARIO")
                        .or(DSL.field("c.tipo", String.class)
                                .eq("SOCIO_COMERCIAL")
                                .and(DSL.val(conNegocios)
                                        .isTrue()
                                        .and(liberadoODespuesDe(negociosDesde))
                                        .or(DSL.field("o.estado", String.class).eq("EN_PROCESO")))));
        if (despuesDe.isPresent()) {
            condicion = condicion.and(DSL.row(solicitada, id)
                    .gt(DSL.row(
                            DSL.val(despuesDe.get().solicitadaEn()),
                            DSL.val(despuesDe.get().ordenId()))));
        }
        return dsl.select(id, solicitada, deNegocio)
                .from(DSL.table(DSL.name("nucleo_financiero", "orden_retiro")).as("o"))
                .join(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera"))
                        .as("c"))
                .on(DSL.field("c.id", UUID.class).eq(DSL.field("o.cuenta_billetera_id", UUID.class)))
                .where(condicion)
                .orderBy(solicitada, id)
                .limit(limite)
                .fetch(f -> new Pendiente(f.value1(), f.value2(), f.value3()));
    }

    private static Condition liberadoODespuesDe(Optional<OffsetDateTime> desde) {
        var liberada = DSL.field("o.liberada_en", OffsetDateTime.class).isNotNull();
        return desde.map(d -> liberada.or(
                        DSL.field("o.solicitada_en", OffsetDateTime.class).ge(d)))
                .orElse(liberada);
    }

    /** El negocio de esa orden; vacio si es de una persona o no existe. */
    public Optional<UUID> negocioDe(DSLContext dsl, UUID ordenId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT c.socio_comercial_id
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.id = ? AND c.tipo = 'SOCIO_COMERCIAL'
                        """,
                        ordenId)
                .map(f -> f.get(0, UUID.class)));
    }

    /** Los de negocio que no salieron, segun si esperan firmas o los toma la proxima corrida. */
    public Acumulados deNegocios(DSLContext dsl, Optional<OffsetDateTime> desde) {
        var f = dsl.fetchSingle(
                """
                SELECT count(*) FILTER (WHERE NOT sale)::int AS esperan, count(*) FILTER (WHERE sale)::int AS salen
                  FROM (SELECT o.liberada_en IS NOT NULL
                               OR coalesce(o.solicitada_en >= CAST(? AS timestamptz), false) AS sale
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.estado = 'AUTORIZADA' AND c.tipo = 'SOCIO_COMERCIAL') r
                """,
                desde.orElse(null));
        return new Acumulados(f.get("esperan", Integer.class), f.get("salen", Integer.class));
    }

    public record Acumulados(int esperanFirmas, int salenSolos) {}

    public record Pendiente(UUID ordenId, OffsetDateTime solicitadaEn, boolean deNegocio) {}
}
