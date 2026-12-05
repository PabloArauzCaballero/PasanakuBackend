package bo.aportaya.transparencia.infraestructura;

import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.dominio.PuntajeDeReputacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code evento_reputacion}, {@code puntaje_reputacion}, sus componentes y las fotos.
 *
 * <p>El evento de reputacion es **append-only**: puntuar un hecho y despues borrarlo
 * dejaria un puntaje que nadie puede reconstruir. Corregir es registrar el evento
 * inverso, con su referencia al original.
 *
 * <p>El puntaje **cuadra con sus componentes** ({@code tg_puntaje_cuadra}, R-REP-03):
 * la base rechaza un total que no sea la suma. Es lo que hace que el numero se pueda
 * apelar.
 */
@Component
public class ReputacionRepositorio {

    /** El evento de este hecho, si ya se registro (R-REP-01). */
    public Optional<UUID> eventoDelHecho(
            DSLContext dsl, UUID usuarioId, String referenciaTipo, UUID referenciaId, String tipo) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("transparencia", "evento_reputacion")))
                .where(DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("referencia_tipo", String.class).eq(referenciaTipo))
                        .and(DSL.field("referencia_origen_id", UUID.class).eq(referenciaId))
                        .and(DSL.field("tipo", String.class).eq(tipo)))
                .fetchOptional(f -> f.get("id", UUID.class));
    }

    public UUID registrarEvento(
            DSLContext dsl,
            UUID usuarioId,
            UUID grupoId,
            UUID participanteId,
            String tipo,
            String referenciaTipo,
            UUID referenciaId,
            BigDecimal impacto,
            String factorAfectado,
            String descripcion,
            String modeloVersion,
            boolean esReversible,
            OffsetDateTime ocurridoEn) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("transparencia", "evento_reputacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("participante_id", UUID.class), participanteId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("referencia_tipo", String.class), referenciaTipo)
                .set(DSL.field("referencia_origen_id", UUID.class), referenciaId)
                .set(DSL.field("impacto", BigDecimal.class), impacto)
                .set(DSL.field("factor_afectado", String.class), factorAfectado)
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("modelo_version", String.class), modeloVersion)
                .set(DSL.field("es_reversible", Boolean.class), esReversible)
                .set(DSL.field("ocurrido_en", OffsetDateTime.class), ocurridoEn)
                .execute();
        return id;
    }

    public Optional<Evento> eventoPorId(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("participante_id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("referencia_tipo", String.class),
                        DSL.field("impacto", BigDecimal.class),
                        DSL.field("factor_afectado", String.class),
                        DSL.field("modelo_version", String.class),
                        DSL.field("es_reversible", Boolean.class))
                .from(DSL.table(DSL.name("transparencia", "evento_reputacion")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(f -> new Evento(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("referencia_tipo", String.class),
                        f.get("impacto", BigDecimal.class),
                        f.get("factor_afectado", String.class),
                        f.get("modelo_version", String.class),
                        f.get("es_reversible", Boolean.class)));
    }

    /** La compensacion de un evento, si ya se registro. */
    public Optional<UUID> compensacionDe(DSLContext dsl, UUID eventoOriginalId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("transparencia", "evento_reputacion")))
                .where(DSL.field("revertido_por_id", UUID.class).eq(eventoOriginalId))
                .fetchOptional(f -> f.get("id", UUID.class));
    }

    /**
     * El evento compensatorio.
     *
     * <p>Va con {@code referencia_origen_id} nulo **a proposito**: la unicidad de
     * R-REP-01 es (usuario, referencia_tipo, referencia_origen_id, tipo) y el catalogo
     * cerrado de {@code ck_evento_reputacion_tipo} no tiene un valor para «reversa»,
     * asi que el compensatorio repite el tipo del original. Con la referencia puesta,
     * chocaria contra el propio evento que viene a deshacer. El vinculo lo lleva
     * {@code revertido_por_id}.
     */
    public UUID registrarCompensacion(
            DSLContext dsl,
            Evento original,
            BigDecimal impacto,
            String descripcion,
            UUID eventoOriginalId,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("transparencia", "evento_reputacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), original.usuarioId())
                .set(DSL.field("grupo_id", UUID.class), original.grupoId())
                .set(DSL.field("participante_id", UUID.class), original.participanteId())
                .set(DSL.field("tipo", String.class), original.tipo())
                .set(DSL.field("referencia_tipo", String.class), original.referenciaTipo())
                .set(DSL.field("referencia_origen_id", UUID.class), (UUID) null)
                .set(DSL.field("impacto", BigDecimal.class), impacto)
                .set(DSL.field("factor_afectado", String.class), original.factorAfectado())
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("modelo_version", String.class), original.modeloVersion())
                .set(DSL.field("es_reversible", Boolean.class), false)
                .set(DSL.field("revertido_por_id", UUID.class), eventoOriginalId)
                .set(DSL.field("ocurrido_en", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /** Cuantos eventos del usuario entran en la ventana del modelo. */
    public int eventosEnVentana(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchCount(
                DSL.table(DSL.name("transparencia", "evento_reputacion")),
                DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("ocurrido_en", OffsetDateTime.class).ge(desde)));
    }

    /** Cuantas veces se repitio ese tipo de evento: define la reincidencia. */
    public int repeticionesDe(DSLContext dsl, UUID usuarioId, String tipo) {
        return dsl.fetchCount(
                DSL.table(DSL.name("transparencia", "evento_reputacion")),
                DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("tipo", String.class).eq(tipo)));
    }

    /**
     * El puntaje VIGENTE del usuario: el de {@code vigente_hasta IS NULL}, que es uno solo
     * ({@code uq_puntaje_reputacion_vigente}, R-REP-02). Los anteriores siguen en la tabla con su vigencia cerrada:
     * son la historia del puntaje y no se leen aca. Quien lea «el vigente» desde otra consulta usa el mismo filtro.
     */
    public Optional<Puntaje> puntajeDe(DSLContext dsl, UUID usuarioId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("puntaje", BigDecimal.class),
                        DSL.field("nivel_confianza", String.class),
                        DSL.field("modelo_version", String.class),
                        DSL.field("eventos_considerados", Integer.class),
                        DSL.field("calculado_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("transparencia", "puntaje_reputacion")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("vigente_hasta").isNull())
                .fetchOptional(f -> new Puntaje(
                        f.get("id", UUID.class),
                        f.get("puntaje", BigDecimal.class),
                        f.get("nivel_confianza", String.class),
                        f.get("modelo_version", String.class),
                        f.get("eventos_considerados", Integer.class),
                        f.get("calculado_en", OffsetDateTime.class)));
    }

    /**
     * Cierra la vigencia del puntaje vigente (R-REP-02, CU-71): {@code vigente_hasta = ahora}. No se borra nada: el
     * puntaje anterior y sus componentes quedan como historia, con su {@code modelo_id}, para explicar el orden de
     * cobro y responder un reclamo. El nuevo se escribe con {@code vigente_desde = ahora}, asi que los rangos
     * {@code [desde, hasta)} no se pisan ({@code ex_puntaje_vigente}).
     *
     * <p>La condicion {@code vigente_hasta IS NULL} va en la escritura (regla 96.3.2): si otro recalculo ya la cerro,
     * esta no toca nada y el INSERT siguiente choca con {@code uq_puntaje_reputacion_vigente} en vez de dejar dos
     * vigentes.
     *
     * @return cuantos puntajes cerro (0 la primera vez, 1 despues)
     */
    public int cerrarVigencia(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return cerrarVigenciaParaRecalcular(dsl, usuarioId, ahora).isPresent() ? 1 : 0;
    }

    /**
     * Cierra el vigente y devuelve el instante en que quedo cerrado, que es donde arranca el puntaje nuevo (H6.S1.M8).
     *
     * <p>El cierre es {@code max(reloj, vigente_desde)}, el mismo criterio que R6-12 en cumplimiento
     * ({@code CalificacionRiesgoRepositorio.instanteDeCambio}). Si el vigente lo escribio otra replica con el reloj
     * adelantado (o hubo un salto de NTP hacia atras), cerrarlo con este reloj daria {@code vigente_hasta <
     * vigente_desde}: {@code ex_puntaje_vigente} rechaza el rango invertido («range lower bound…») y el recalculo se
     * pierde. El maximo se toma en la escritura, contra el valor de la fila, no con un SELECT previo (regla 96.3.2).
     * Abrir el nuevo en el instante devuelto deja la sucesion de vigencias sin huecos ni solapes.
     *
     * @return el {@code vigente_hasta} escrito, o vacio si no habia vigente (primera vez, u otro recalculo ya lo cerro)
     */
    public Optional<OffsetDateTime> cerrarVigenciaParaRecalcular(DSLContext dsl, UUID usuarioId, OffsetDateTime reloj) {
        var vigenteDesde = DSL.field("vigente_desde", OffsetDateTime.class);
        var vigenteHasta = DSL.field("vigente_hasta", OffsetDateTime.class);
        return dsl.update(DSL.table(DSL.name("transparencia", "puntaje_reputacion")))
                .set(vigenteHasta, DSL.greatest(DSL.val(reloj, OffsetDateTime.class), vigenteDesde))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(vigenteHasta.isNull())
                .returningResult(vigenteHasta)
                .fetchOptional(r -> r.get(vigenteHasta));
    }

    /**
     * Escribe el puntaje con sus componentes.
     *
     * <p>El orden importa y **es el contrario al que uno esperaria**. La clave foranea
     * {@code fk_componente_score_puntaje_id} no es diferible: un componente no se puede
     * escribir antes que su puntaje. El disparador que verifica que el total cuadre con
     * la suma ({@code tg_puntaje_cuadra}, R-REP-03) si es
     * {@code DEFERRABLE INITIALLY DEFERRED}, y por eso corre al confirmar, cuando los
     * componentes ya estan. Primero el puntaje, despues sus partes, y la base verifica
     * al final.
     */
    public UUID guardarPuntaje(
            DSLContext dsl,
            UUID usuarioId,
            UUID modeloId,
            String modeloVersion,
            PuntajeDeReputacion.Resultado resultado,
            IndicadoresDeReputacion indicadores,
            int eventosConsiderados,
            OffsetDateTime ahora,
            OffsetDateTime proximoRecalculo) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("transparencia", "puntaje_reputacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("modelo_id", UUID.class), modeloId)
                .set(DSL.field("puntaje", BigDecimal.class), resultado.puntaje())
                .set(DSL.field("nivel_confianza", String.class), resultado.nivelDeConfianza())
                .set(DSL.field("indice_puntualidad", BigDecimal.class), indicadores.puntualidad())
                .set(DSL.field("tasa_incumplimiento", BigDecimal.class), indicadores.incumplimiento())
                .set(DSL.field("monto_total_aportado", BigDecimal.class), indicadores.montoAportado())
                .set(DSL.field("grupos_completados", Short.class), (short) indicadores.gruposCompletados())
                .set(DSL.field("grupos_abandonados", Short.class), (short) indicadores.gruposAbandonados())
                .set(DSL.field("incumplimientos_abiertos", Short.class), (short) indicadores.incumplimientosAbiertos())
                .set(DSL.field("antiguedad_meses", Short.class), (short) indicadores.antiguedadMeses())
                .set(DSL.field("eventos_considerados", Integer.class), eventosConsiderados)
                .set(DSL.field("modelo_version", String.class), modeloVersion)
                .set(DSL.field("vigente_desde", OffsetDateTime.class), ahora)
                .set(DSL.field("calculado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("proximo_recalculo_en", OffsetDateTime.class), proximoRecalculo)
                .execute();

        for (var componente : resultado.componentes()) {
            dsl.insertInto(DSL.table(DSL.name("transparencia", "componente_score")))
                    .set(DSL.field("id", UUID.class), UUID.randomUUID())
                    .set(DSL.field("puntaje_id", UUID.class), id)
                    .set(DSL.field("codigo_factor", String.class), componente.codigo())
                    .set(DSL.field("valor_crudo", BigDecimal.class), componente.valorCrudo())
                    .set(DSL.field("valor_normalizado", BigDecimal.class), componente.valorNormalizado())
                    .set(DSL.field("contribucion", BigDecimal.class), componente.contribucion())
                    .set(DSL.field("tendencia", String.class), componente.tendencia())
                    .execute();
        }
        return id;
    }

    public record Evento(
            UUID id,
            UUID usuarioId,
            UUID grupoId,
            UUID participanteId,
            String tipo,
            String referenciaTipo,
            BigDecimal impacto,
            String factorAfectado,
            String modeloVersion,
            boolean esReversible) {}

    public record Puntaje(
            UUID id,
            BigDecimal puntaje,
            String nivelConfianza,
            String modeloVersion,
            int eventosConsiderados,
            OffsetDateTime calculadoEn) {}
}
