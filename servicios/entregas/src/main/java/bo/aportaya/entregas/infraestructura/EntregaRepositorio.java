package bo.aportaya.entregas.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code entrega_fondo}, {@code deduccion_entrega} y {@code validacion_pre_entrega}.
 *
 * <p>{@code tg_deduccion_recalcula} recalcula los totales de la entrega cada vez que se
 * agrega o quita una deduccion: los importes de la cabecera **no se escriben a mano**.
 * Si se pudieran, un neto y sus deducciones podrian dejar de coincidir sin que nada
 * avise.
 */
@Component
public class EntregaRepositorio {

    public Optional<Entrega> ver(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "entrega_fondo")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(this::aEntrega);
    }

    /** Con candado: dos autorizaciones de la misma entrega se ponen en fila. */
    public Optional<Entrega> bloquear(DSLContext dsl, UUID id) {
        return dsl.select(campos())
                .from(DSL.table(DSL.name("entregas", "entrega_fondo")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(this::aEntrega);
    }

    /**
     * Las deducciones VIGENTES de la entrega (las no revertidas), por tipo, en la moneda de la entrega: lo que el asiento del
     * desembolso tiene que explicar linea por linea (regla 91.3.4).
     */
    public List<bo.aportaya.entregas.dominio.AsientoDeEntrega.Deduccion> deduccionesVigentes(
            DSLContext dsl, UUID entregaId, Moneda moneda) {
        return dsl.select(DSL.field("tipo", String.class), DSL.field("monto", BigDecimal.class))
                .from(DSL.table(DSL.name("entregas", "deduccion_entrega")))
                .where(DSL.field("entrega_id", UUID.class).eq(entregaId))
                .and(DSL.field("revertida_en").isNull())
                .orderBy(DSL.field("aplicada_en"), DSL.field("id"))
                .fetch(r -> new bo.aportaya.entregas.dominio.AsientoDeEntrega.Deduccion(
                        r.get(0, String.class), Dinero.de(r.get(1, BigDecimal.class), moneda)));
    }

    public UUID crear(
            DSLContext dsl,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID cupoId,
            UUID beneficiarioId,
            Dinero bruto,
            String metodoDesembolso,
            LocalDate fechaProgramada) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "entrega_fondo")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("periodo_id", UUID.class), periodoId)
                .set(DSL.field("turno_id", UUID.class), turnoId)
                .set(DSL.field("cupo_id", UUID.class), cupoId)
                .set(DSL.field("beneficiario_participante_id", UUID.class), beneficiarioId)
                .set(DSL.field("monto_bolsa_bruto", BigDecimal.class), bruto.monto())
                .set(DSL.field("total_deducciones", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("monto_neto_a_entregar", BigDecimal.class), bruto.monto())
                .set(DSL.field("monto_efectivamente_entregado", BigDecimal.class), BigDecimal.ZERO)
                .set(DSL.field("moneda", String.class), bruto.moneda().name())
                .set(DSL.field("estado", String.class), "PROGRAMADA")
                .set(DSL.field("metodo_desembolso", String.class), metodoDesembolso)
                .set(DSL.field("fecha_programada", LocalDate.class), fechaProgramada)
                .set(DSL.field("version", Integer.class), 0)
                .execute();
        return id;
    }

    /**
     * Mueve el estado desde el que se espera, con version optimista encima, y deja la fila de historial en la misma
     * transaccion (B3, EJEC10): una transicion sin su fila es una transicion que nadie puede reconstruir despues.
     *
     * @param estadoLeido el estado de la entrega cuando se leyo con esa version: es el {@code estado_anterior}
     * @param ejecutadoPor quien la mueve; {@code null} cuando la mueve el sistema
     */
    public boolean cambiarEstado(
            DSLContext dsl,
            UUID id,
            String estadoLeido,
            List<String> desde,
            String hacia,
            int versionLeida,
            String motivo,
            UUID ejecutadoPor,
            OffsetDateTime ahora) {
        boolean movida = dsl.update(DSL.table(DSL.name("entregas", "entrega_fondo")))
                        .set(DSL.field("estado", String.class), hacia)
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).in(desde))
                                .and(DSL.field("estado", String.class).eq(estadoLeido))
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
        if (movida) {
            registrarTransicion(dsl, id, estadoLeido, hacia, motivo, ejecutadoPor, ahora);
        }
        return movida;
    }

    public boolean autorizar(
            DSLContext dsl, UUID id, String estadoLeido, UUID autorizadaPor, OffsetDateTime ahora, int versionLeida) {
        return autorizar(
                dsl,
                id,
                estadoLeido,
                autorizadaPor,
                ahora,
                versionLeida,
                "Autorizada con ENTREGA_AUTORIZAR: la firma de que corresponde pagarle al beneficiario");
    }

    /**
     * H3.S2.M1 · {@code autorizadaPor} nulo es el actor SISTEMA (no es una persona, y la columna es FK a un usuario):
     * el historial dice en {@code motivo} que la autorizo el sistema y por que.
     */
    public boolean autorizar(
            DSLContext dsl,
            UUID id,
            String estadoLeido,
            UUID autorizadaPor,
            OffsetDateTime ahora,
            int versionLeida,
            String motivo) {
        boolean autorizada = dsl.update(DSL.table(DSL.name("entregas", "entrega_fondo")))
                        .set(DSL.field("estado", String.class), "AUTORIZADA")
                        .set(DSL.field("autorizada_por", UUID.class), autorizadaPor)
                        .set(DSL.field("fecha_autorizacion", OffsetDateTime.class), ahora)
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).in("PROGRAMADA", "LISTA_PARA_ENTREGA"))
                                .and(DSL.field("estado", String.class).eq(estadoLeido))
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
        if (autorizada) {
            registrarTransicion(dsl, id, estadoLeido, "AUTORIZADA", motivo, autorizadaPor, ahora);
        }
        return autorizada;
    }

    /**
     * Anota quien emite la orden de desembolso (R1, EJEC10). La base lo respalda con {@code ck_entrega_segregacion}:
     * {@code ejecutada_por} nunca puede ser {@code autorizada_por}, aunque la aplicacion se equivoque.
     */
    public boolean marcarEjecutor(DSLContext dsl, UUID id, UUID ejecutadaPor, int versionLeida) {
        return dsl.update(DSL.table(DSL.name("entregas", "entrega_fondo")))
                        .set(DSL.field("ejecutada_por", UUID.class), ejecutadaPor)
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).eq("AUTORIZADA"))
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    /** {@code historial_estado_entrega} es append-only (R-AUD-01): esta es la unica escritura que admite. */
    private static void registrarTransicion(
            DSLContext dsl,
            UUID entregaId,
            String anterior,
            String nuevo,
            String motivo,
            UUID ejecutadoPor,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("entregas", "historial_estado_entrega")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entrega_id", UUID.class), entregaId)
                .set(DSL.field("estado_anterior", String.class), anterior)
                .set(DSL.field("estado_nuevo", String.class), nuevo)
                .set(DSL.field("motivo", String.class), motivo.length() > 200 ? motivo.substring(0, 200) : motivo)
                .set(DSL.field("ejecutado_por", UUID.class), ejecutadoPor)
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    /** Las validaciones bloqueantes que no pasaron. Sin esto la entrega no sale. */
    public int bloqueantesSinAprobar(DSLContext dsl, UUID entregaId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("entregas", "validacion_pre_entrega")),
                DSL.field("entrega_id", UUID.class)
                        .eq(entregaId)
                        .and(DSL.field("es_bloqueante", Boolean.class).isTrue())
                        .and(DSL.field("resultado", String.class).eq("RECHAZADA")));
    }

    public UUID registrarValidacion(
            DSLContext dsl,
            UUID entregaId,
            UUID reglaId,
            String resultado,
            String esperado,
            String obtenido,
            boolean esBloqueante) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("entregas", "validacion_pre_entrega")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("entrega_id", UUID.class), entregaId)
                .set(DSL.field("regla_id", UUID.class), reglaId)
                .set(DSL.field("resultado", String.class), resultado)
                .set(DSL.field("valor_esperado", String.class), esperado)
                .set(DSL.field("valor_obtenido", String.class), obtenido)
                .set(DSL.field("es_bloqueante", Boolean.class), esBloqueante)
                .execute();
        return id;
    }

    /**
     * Las entregas ya hechas de las que nunca salio el aviso {@code tipo}, de la mas vieja a la mas nueva, bloqueadas: otra
     * replica toma las siguientes.
     */
    public List<Entrega> entregadasSinAviso(DSLContext dsl, String tipo, int limite) {
        var e = DSL.table(DSL.name("entregas", "entrega_fondo"));
        return dsl.select(campos())
                .from(e)
                .where(DSL.field("estado", String.class).eq("ENTREGADA"))
                .and(DSL.notExists(DSL.selectOne()
                        .from(DSL.table(DSL.name("entregas", "evento_dominio")).as("ev"))
                        .where(DSL.field("ev.agregado_id", UUID.class)
                                .eq(DSL.field(DSL.name("entregas", "entrega_fondo", "id"), UUID.class)))
                        .and(DSL.field("ev.tipo", String.class).eq(tipo))))
                .orderBy(DSL.field("fecha_entrega"), DSL.field(DSL.name("entregas", "entrega_fondo", "id")))
                .limit(limite)
                .forUpdate()
                .skipLocked()
                .fetch(this::aEntrega);
    }

    private List<org.jooq.Field<?>> campos() {
        return List.of(
                DSL.field("id", UUID.class),
                DSL.field("grupo_id", UUID.class),
                DSL.field("periodo_id", UUID.class),
                DSL.field("turno_id", UUID.class),
                DSL.field("beneficiario_participante_id", UUID.class),
                DSL.field("cuenta_destino_id", UUID.class),
                DSL.field("monto_bolsa_bruto", BigDecimal.class),
                DSL.field("total_deducciones", BigDecimal.class),
                DSL.field("monto_neto_a_entregar", BigDecimal.class),
                DSL.field("moneda", String.class),
                DSL.field("estado", String.class),
                DSL.field("autorizada_por", UUID.class),
                DSL.field("version", Integer.class));
    }

    private Entrega aEntrega(org.jooq.Record f) {
        Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
        return new Entrega(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("periodo_id", UUID.class),
                f.get("turno_id", UUID.class),
                f.get("beneficiario_participante_id", UUID.class),
                f.get("cuenta_destino_id", UUID.class),
                Dinero.de(f.get("monto_bolsa_bruto", BigDecimal.class), moneda),
                Dinero.de(f.get("total_deducciones", BigDecimal.class), moneda),
                Dinero.de(f.get("monto_neto_a_entregar", BigDecimal.class), moneda),
                f.get("estado", String.class),
                f.get("autorizada_por", UUID.class),
                f.get("version", Integer.class));
    }

    public record Entrega(
            UUID id,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID beneficiarioId,
            UUID cuentaDestinoId,
            Dinero bruto,
            Dinero totalDeducciones,
            Dinero neto,
            String estado,
            UUID autorizadaPor,
            int version) {}

    /**
     * R10-01 · el usuario al que le pertenece el cobro de la entrega, con la misma funcion que usa el trigger R-DES-02
     * (vive en el esquema de entregas, R10-17, y solo lee tablas de entregas):
     * el comprador del titulo si hubo cesion, si no el titular del turno que publico grupos. Vacio si no se sabe.
     */
    public Optional<UUID> usuarioBeneficiario(DSLContext dsl, UUID entregaId) {
        return Optional.ofNullable(dsl.fetchOne("SELECT entregas.fn_ent_usuario_beneficiario(?)", entregaId)
                .get(0, UUID.class));
    }
}
