package bo.aportaya.plataforma.mensajeria;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.ObjectProvider;

/**
 * CU-191 · Los envios fallidos del outbox PROPIO, para que cada servicio los publique por su API: nadie lee el esquema de
 * otro (ADR-017). Sale de la tabla el identificador, el tipo, la fecha y los intentos; el texto del error solo se
 * clasifica en una frase fija ({@link MotivoDeEnvio}) y el cuerpo del evento no se consulta.
 */
public class EnviosFallidos {

    private final String esquema;
    private final ObjectProvider<DSLContext> base;

    public EnviosFallidos(String esquema, ObjectProvider<DSLContext> base) {
        this.esquema = esquema;
        this.base = base;
    }

    /**
     * Los mas viejos primero, con el identificador de desempate. {@code despuesDe} es el ultimo recibido; uno que no
     * existe deja la pagina vacia.
     */
    public PaginaDeEnviosFallidos pagina(UUID despuesDe, int limite) {
        var dsl = base.getObject();
        var tabla = DSL.table(DSL.name(esquema, "evento_dominio"));
        var fecha = DSL.field("ocurrido_en", OffsetDateTime.class);
        var id = DSL.field("id", UUID.class);
        var desde = despuesDe == null
                ? DSL.noCondition()
                : DSL.row(fecha, id).gt(DSL.select(fecha, id).from(tabla).where(id.eq(despuesDe)));
        var envios = dsl.select(
                        id,
                        DSL.field("tipo", String.class),
                        fecha,
                        DSL.field("intentos", Integer.class),
                        DSL.field("ultimo_error", String.class))
                .from(tabla)
                .where(DSL.field("estado").in("PENDIENTE", "TOMADO", "FALLIDO"))
                .and(DSL.field("ultimo_error").isNotNull())
                .and(desde)
                .orderBy(fecha, id)
                .limit(limite + 1)
                .fetch(f -> envio(f.value1(), f.value2(), f.value3(), f.value4(), f.value5()));
        boolean hayMas = envios.size() > limite;
        return new PaginaDeEnviosFallidos(hayMas ? envios.subList(0, limite) : envios, hayMas);
    }

    /** Un aviso no declarado visible no dice ni su nombre ni un motivo que lo distinga de otro reservado. */
    private static EnvioFallido envio(UUID id, String tipo, OffsetDateTime fecha, int intentos, String error) {
        return TiposVisibles.es(tipo)
                ? new EnvioFallido(id, tipo, fecha, intentos, MotivoDeEnvio.enPalabras(error))
                : new EnvioFallido(id, TiposVisibles.RESERVADO, fecha, intentos, TiposVisibles.MOTIVO_RESERVADO);
    }
}
