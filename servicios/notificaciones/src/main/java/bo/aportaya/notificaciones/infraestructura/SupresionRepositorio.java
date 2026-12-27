package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.Canal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code lista_supresion}: a quien NO se le escribe, y por que canal.
 *
 * <p>La supresion **nunca se fuerza**. Un aviso obligatorio tampoco la pisa: si
 * alguien pidio que no le escriban por WhatsApp, el aviso obligatorio sale por otro
 * canal, no por ese. Forzarlo convertiria un pedido explicito en una sugerencia.
 */
@Component
public class SupresionRepositorio {

    public boolean estaSuprimido(DSLContext dsl, String identificador, Canal canal, String categoria) {
        return dsl.fetchCount(
                        DSL.table(DSL.name("notificaciones", "lista_supresion")),
                        DSL.field("identificador").eq(identificador),
                        DSL.field("canal").eq(canal.name()),
                        DSL.field("categoria").eq(categoria),
                        DSL.field("activa", Boolean.class).isTrue())
                > 0;
    }

    /** ¿Ese destino pidio no recibir la categoria (o nada) por algun canal, este encendido o no? */
    public boolean estaSuprimidoEnAlguno(DSLContext dsl, String identificador, String categoria) {
        return dsl.fetchExists(
                DSL.table(DSL.name("notificaciones", "lista_supresion")),
                DSL.field("identificador").eq(identificador),
                DSL.field("categoria").in(categoria, "TODAS"),
                DSL.field("activa", Boolean.class).isTrue());
    }

    /**
     * ¿Algun canal del usuario esta dado de baja para la categoria (o para TODAS)?
     *
     * <p>Es la misma pregunta que hace {@code tg_notificacion_supresion} antes de insertar la notificacion: hacerla
     * aca primero deja el motivo como rastro en vez de una excepcion de la base que tumba la transaccion entera.
     */
    public boolean estaSuprimidoElUsuario(DSLContext dsl, UUID usuarioId, String categoria) {
        return dsl.fetchExists(dsl.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "lista_supresion")).as("s"))
                .join(DSL.table(DSL.name("notificaciones", "canal_vinculado")).as("c"))
                .on(DSL.field("c.identificador").eq(DSL.field("s.identificador")))
                .where(DSL.field("c.usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("s.activa", Boolean.class).isTrue())
                .and(DSL.field("s.categoria")
                        .eq(categoria)
                        .or(DSL.field("s.categoria").eq("TODAS"))));
    }

    public UUID suprimir(
            DSLContext dsl,
            String identificador,
            Canal canal,
            String motivo,
            String categoria,
            boolean permanente,
            OffsetDateTime momento) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("notificaciones", "lista_supresion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("identificador", String.class), identificador)
                .set(DSL.field("canal", String.class), canal.name())
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("categoria", String.class), categoria)
                .set(DSL.field("activa", Boolean.class), true)
                .set(DSL.field("permanente", Boolean.class), permanente)
                .set(DSL.field("agregado_en", OffsetDateTime.class), momento)
                .onConflictDoNothing()
                .execute();
        return id;
    }
}
