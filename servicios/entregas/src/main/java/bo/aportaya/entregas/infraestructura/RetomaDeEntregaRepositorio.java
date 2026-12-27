package bo.aportaya.entregas.infraestructura;

import static bo.aportaya.entregas.infraestructura.SagaDeEntregaAutomaticaRepositorio.TIPO;

import bo.aportaya.entregas.dominio.EntregaDetenida;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El pedido de volver a intentar una entrega {@code FALLIDA}, guardado en su saga. Cada retoma confirmada queda en
 * {@code datos.retomas} y, en la misma transaccion, cada acto en la bitacora. Las condiciones van en el {@code UPDATE}
 * (regla 96.3.2): si otra persona gano la carrera, no cambia ninguna fila.
 */
@Component
public class RetomaDeEntregaRepositorio {

    private static final String COLUMNAS =
            """
            SELECT clave_negocio::uuid AS periodo, (datos ->> 'grupoId')::uuid AS grupo, estado,
                   datos ->> 'espera' AS motivo, coalesce((datos ->> 'intentos')::int, 0) AS intentos,
                   coalesce((datos ->> 'atascadaDesde')::timestamptz, (datos ->> 'fallidaEn')::timestamptz, actualizado_en)
                       AS desde,
                   (datos ->> 'proximoEn')::timestamptz AS proximo, (datos #>> '{retoma,pedidaPor}')::uuid AS pedida_por,
                   (datos #>> '{retoma,pedidaEn}')::timestamptz AS pedida_en, datos #>> '{retoma,motivo}' AS motivo_retoma
              FROM entregas.estado_saga
             WHERE tipo_saga = ?
            """;

    public List<EntregaDetenida> detenidas(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.resultQuery(
                        COLUMNAS
                                + """
                                   AND (estado = 'FALLIDA' OR (estado = 'INICIADA' AND datos ->> 'atascadaDesde' IS NOT NULL))
                                   AND (?::text IS NULL OR clave_negocio > ?::text)
                                 ORDER BY clave_negocio
                                 LIMIT ?
                                """,
                        TIPO,
                        texto(despuesDe),
                        texto(despuesDe),
                        limite)
                .fetch(RetomaDeEntregaRepositorio::mapear);
    }

    /** La saga {@code FALLIDA} del periodo, bloqueada: dos personas a la vez se ponen en fila. */
    public Optional<EntregaDetenida> bloquearFallida(DSLContext dsl, UUID periodoId) {
        return dsl.resultQuery(
                        COLUMNAS + " AND clave_negocio = ? AND estado = 'FALLIDA' FOR UPDATE",
                        TIPO,
                        periodoId.toString())
                .fetchOptional(RetomaDeEntregaRepositorio::mapear);
    }

    public boolean pedir(DSLContext dsl, UUID periodoId, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE entregas.estado_saga
                           SET datos = datos || jsonb_build_object('retoma', jsonb_build_object(
                                   'pedidaPor', ?::text, 'pedidaEn', ?::text, 'motivo', ?::text))
                         WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'FALLIDA'
                           AND datos -> 'retoma' IS NULL
                        """,
                        quien.toString(),
                        ahora.toString(),
                        motivo,
                        TIPO,
                        periodoId.toString())
                == 1;
    }

    /** Vuelve a {@code INICIADA}, con los intentos en cero. Nunca la confirma quien la pidio. */
    public boolean confirmar(DSLContext dsl, UUID periodoId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE entregas.estado_saga
                           SET estado = 'INICIADA', paso = 0, actualizado_en = now(),
                               datos = (datos - 'retoma' - 'espera' - 'intentos' - 'proximoEn' - 'atascadaDesde' - 'fallidaEn')
                                       || jsonb_build_object('retomas', coalesce(datos -> 'retomas', '[]'::jsonb)
                                           || jsonb_build_array((datos -> 'retoma') || jsonb_build_object(
                                               'confirmadaPor', ?::text, 'confirmadaEn', ?::text,
                                               'falla', datos -> 'espera')))
                         WHERE tipo_saga = ? AND clave_negocio = ? AND estado = 'FALLIDA'
                           AND datos #>> '{retoma,pedidaPor}' <> ?
                        """,
                        quien.toString(),
                        ahora.toString(),
                        TIPO,
                        periodoId.toString(),
                        quien.toString())
                == 1;
    }

    /**
     * La fila de {@code comun.bitacora_evento} (solo altas): quien pidio o confirmo, sobre que periodo y por que. Es la
     * prueba de los dos actos; lo de {@code datos} es para mostrarlos.
     */
    public void bitacora(
            DSLContext dsl,
            UUID periodoId,
            String accion,
            UUID quien,
            String rol,
            UUID correlacion,
            String motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), "entrega_automatica")
                .set(DSL.field("entidad_id", UUID.class), periodoId)
                .set(DSL.field("accion", String.class), accion)
                .set(DSL.field("actor_usuario_id", UUID.class), quien)
                .set(DSL.field("actor_rol", String.class), rol)
                .set(DSL.field("origen", String.class), "PANEL_ADMIN")
                .set(DSL.field("correlation_id", UUID.class), correlacion)
                .set(DSL.field("campos_modificados", String.class), "estado")
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    private static String texto(UUID id) {
        return id == null ? null : id.toString();
    }

    private static EntregaDetenida mapear(org.jooq.Record r) {
        return new EntregaDetenida(
                r.get("periodo", UUID.class),
                r.get("grupo", UUID.class),
                r.get("estado", String.class),
                r.get("motivo", String.class),
                r.get("intentos", Integer.class),
                r.get("desde", OffsetDateTime.class),
                r.get("proximo", OffsetDateTime.class),
                r.get("pedida_por", UUID.class),
                r.get("pedida_en", OffsetDateTime.class),
                r.get("motivo_retoma", String.class));
    }
}
