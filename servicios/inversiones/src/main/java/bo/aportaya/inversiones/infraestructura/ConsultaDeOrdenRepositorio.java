package bo.aportaya.inversiones.infraestructura;

import static bo.aportaya.inversiones.infraestructura.Sql.f;
import static bo.aportaya.inversiones.infraestructura.Sql.t;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Cuando se le vuelve a preguntar al aliado por una orden, y cuales siguen sin respuesta. */
@Component
public class ConsultaDeOrdenRepositorio {

    /** Con plata apartada y sin desenlace. */
    public static final List<String> SIN_DESENLACE = List.of("RETENIDA", "ENVIADA", "INCIERTA", "POR_COBRAR");

    public record Reclamada(UUID id, String estado) {}

    public record SinRespuesta(
            UUID ordenId,
            UUID usuarioId,
            UUID productoId,
            BigDecimal monto,
            String moneda,
            String estado,
            OffsetDateTime creadaEn,
            int consultas,
            Optional<OffsetDateTime> proximaConsulta,
            Optional<String> ultimoResultado) {}

    /**
     * Toma las que les toca y mueve su proxima consulta ANTES de preguntar: dos replicas no preguntan por la misma, y si el
     * proceso muere a mitad, la siguiente vuelta la retoma. La espera se duplica en cada consulta hasta {@code tope} y no
     * se deja nunca de insistir. Tambien las que se liberaron a mano: si el aliado confirma tarde, hay que enterarse.
     */
    public List<Reclamada> reclamar(
            DSLContext dsl,
            Collection<String> estados,
            Duration base,
            Duration tope,
            int limite,
            OffsetDateTime ahora) {
        return dsl.fetch(
                        """
                        UPDATE inversiones.orden_inversion o
                           SET cantidad_consultas = o.cantidad_consultas + 1,
                               proxima_consulta = cast(? as timestamptz) + make_interval(secs =>
                                   least(cast(? as numeric) * power(2, least(o.cantidad_consultas + 1, 30)), cast(? as numeric))::double precision)
                         WHERE o.id IN (SELECT c.id FROM inversiones.orden_inversion c
                                         WHERE (c.estado = ANY (cast(? as text[]))
                                                AND coalesce(c.proxima_consulta, c.creada_en + make_interval(secs => ?)) <= cast(? as timestamptz))
                                            OR (c.estado = 'RECHAZADA' AND c.proxima_consulta <= cast(? as timestamptz))
                                         ORDER BY coalesce(c.proxima_consulta, c.creada_en), c.id
                                         LIMIT ? FOR UPDATE SKIP LOCKED)
                        RETURNING o.id, o.estado
                        """,
                        ahora,
                        base.toSeconds(),
                        tope.toSeconds(),
                        estados.toArray(String[]::new),
                        (double) base.toSeconds(),
                        ahora,
                        ahora,
                        limite)
                .map(r -> new Reclamada(r.get("id", UUID.class), r.get("estado", String.class)));
    }

    public void anotar(DSLContext dsl, UUID ordenId, String resultado) {
        dsl.update(t("orden_inversion"))
                .set(f("ultimo_resultado", String.class), resultado)
                .where(f("id", UUID.class).eq(ordenId))
                .execute();
    }

    /** {@code null} deja de preguntar. */
    public void proxima(DSLContext dsl, UUID ordenId, OffsetDateTime cuando) {
        dsl.update(t("orden_inversion"))
                .set(f("proxima_consulta", OffsetDateTime.class), cuando)
                .where(f("id", UUID.class).eq(ordenId))
                .execute();
    }

    /** Las que esperan, y las que el aliado confirmo despues de devolver la plata; la mas vieja primero. */
    public List<SinRespuesta> sinRespuesta(DSLContext dsl, int limite) {
        return dsl.selectFrom(t("orden_inversion"))
                .where(aLaVista())
                .orderBy(f("creada_en", OffsetDateTime.class), f("id", UUID.class))
                .limit(limite)
                .fetch(r -> new SinRespuesta(
                        r.get("id", UUID.class),
                        r.get("usuario_id", UUID.class),
                        r.get("producto_inversion_id", UUID.class),
                        r.get("monto", BigDecimal.class),
                        r.get("moneda", String.class),
                        r.get("estado", String.class),
                        r.get("creada_en", OffsetDateTime.class),
                        r.get("cantidad_consultas", Integer.class),
                        Optional.ofNullable(r.get("proxima_consulta", OffsetDateTime.class)),
                        Optional.ofNullable(r.get("ultimo_resultado", String.class))));
    }

    public OffsetDateTime creadaEn(DSLContext dsl, UUID ordenId) {
        return dsl.select(f("creada_en", OffsetDateTime.class))
                .from(t("orden_inversion"))
                .where(f("id", UUID.class).eq(ordenId))
                .fetchOne(0, OffsetDateTime.class);
    }

    public int contarSinRespuesta(DSLContext dsl) {
        return dsl.fetchCount(t("orden_inversion"), aLaVista());
    }

    private static Condition aLaVista() {
        return f("estado", String.class)
                .in(SIN_DESENLACE)
                .or(f("id", UUID.class)
                        .in(org.jooq
                                .impl
                                .DSL
                                .select(f("orden_inversion_id", UUID.class))
                                .from(t("resolucion_orden"))
                                .where(f("confirmacion_tardia_en", OffsetDateTime.class)
                                        .isNotNull())));
    }
}
