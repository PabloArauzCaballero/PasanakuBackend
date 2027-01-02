package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.GestionYaIniciada;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * La lista de restriccion y el reemplazo.
 *
 * <p>Lo que pasa **despues** de que el fondo cubrio: a quien se restringe y quien ocupa el lugar que quedo vacio.
 * El aval entre participantes y su subrogacion al avalista se retiraron (P-03, F2.L2.M04): el fondo del grupo cubre
 * esos casos (modelo A, F3.L2.M05). Como termina un
 * grupo que ya no puede seguir esta en {@link DisolucionRepositorio}, porque disolver
 * no es gestionar un incumplimiento: es cerrar el grupo entero.
 */
@Component
public class GestionRepositorio {

    /** El modelo no tiene un estado propio para cancelar: un reemplazo que no llego a hacerse es FALLIDO. */
    public static final String REEMPLAZO_CANCELADO = "FALLIDO";

    // --------------------------------------------------------- restriccion

    /**
     * Poner o levantar restricciones de una persona se hace en fila (R-GAR-05): hasta el fin de la transaccion, quien
     * la restringe y el pago que salda su deuda no se cruzan.
     */
    public void bloquearPersona(DSLContext dsl, UUID usuarioId) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "restriccion-de-persona:" + usuarioId);
    }

    /** La primera restriccion vigente de un usuario, si tiene. */
    public Optional<Restriccion> restriccionVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime momento) {
        return restriccionesVigentes(dsl, usuarioId, momento).stream().findFirst();
    }

    /**
     * Todas las vigentes, la mas antigua primero. La regla es una por persona (R-GAR-05), pero la tabla no lo impide y
     * puede haber filas anteriores: quien lee tiene que tolerarlas.
     */
    public List<Restriccion> restriccionesVigentes(DSLContext dsl, UUID usuarioId, OffsetDateTime momento) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("nivel_restriccion", String.class),
                        DSL.field("incluido_en", OffsetDateTime.class),
                        DSL.field("vigente_hasta", OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field("usuario_id", UUID.class)
                        .eq(usuarioId)
                        .and(DSL.field("retirado_en", OffsetDateTime.class).isNull())
                        .and(DSL.field("vigente_hasta", OffsetDateTime.class)
                                .isNull()
                                .or(DSL.field("vigente_hasta", OffsetDateTime.class)
                                        .gt(momento))))
                .orderBy(DSL.field("incluido_en"), DSL.field("id"))
                .fetch(f -> new Restriccion(
                        f.get("id", UUID.class),
                        f.get("nivel_restriccion", String.class),
                        f.get("incluido_en", OffsetDateTime.class),
                        f.get("vigente_hasta", OffsetDateTime.class)));
    }

    public UUID restringir(
            DSLContext dsl,
            UUID usuarioId,
            UUID registroOrigenId,
            String motivo,
            String nivel,
            Dinero montoAdeudado,
            OffsetDateTime desde,
            OffsetDateTime hasta) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("registro_origen_id", UUID.class), registroOrigenId)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("nivel_restriccion", String.class), nivel)
                .set(DSL.field("monto_adeudado", BigDecimal.class), montoAdeudado.monto())
                .set(DSL.field("incluido_en", OffsetDateTime.class), desde)
                .set(DSL.field("vigente_hasta", OffsetDateTime.class), hasta)
                .execute();
        return id;
    }

    /** El levantamiento **se motiva** (R-GAR-05): sin motivo escrito no se levanta. */
    public boolean levantar(DSLContext dsl, UUID id, UUID retiradoPor, String motivo, OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                        .set(DSL.field("retirado_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("retirado_por", UUID.class), retiradoPor)
                        .set(DSL.field("motivo_retiro", String.class), motivo)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("retirado_en", OffsetDateTime.class)
                                        .isNull()))
                        .execute()
                == 1;
    }

    /**
     * El del sistema al quedar pagada la deuda: sin nombre de nadie, y la falta de deuda es condicion de la misma
     * escritura.
     */
    public boolean levantarSinDeuda(DSLContext dsl, UUID id, UUID usuarioId, String motivo, OffsetDateTime ahora) {
        var estados = new java.util.ArrayList<>(DeudaRepositorio.VIVAS);
        estados.add("CASTIGADA");
        return dsl.update(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                        .set(DSL.field("retirado_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("motivo_retiro", String.class), motivo)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("retirado_en", OffsetDateTime.class)
                                        .isNull())
                                .andNotExists(DSL.selectOne()
                                        .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                                        .where(DSL.field(DSL.name("deuda_participante", "usuario_id"), UUID.class)
                                                .eq(usuarioId)
                                                .and(DSL.field("saldo_actual", BigDecimal.class)
                                                        .gt(BigDecimal.ZERO))
                                                .and(DSL.field(DSL.name("deuda_participante", "estado"), String.class)
                                                        .in(estados)))))
                        .execute()
                == 1;
    }

    /** El expediente del que nacio. */
    public UUID expedienteDeOrigen(DSLContext dsl, UUID restriccionId) {
        return dsl.select(DSL.field("registro_origen_id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field("id", UUID.class).eq(restriccionId))
                .fetchSingle(0, UUID.class);
    }

    /** A quien alcanza esa restriccion. */
    public UUID restringido(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("usuario_id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchSingle(0, UUID.class);
    }

    /** Las que nacieron de ese expediente y siguen sin levantar (una; en datos viejos puede haber mas). */
    public List<UUID> restriccionesNacidasDe(DSLContext dsl, UUID expedienteId) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field("registro_origen_id", UUID.class)
                        .eq(expedienteId)
                        .and(DSL.field("retirado_en", OffsetDateTime.class).isNull()))
                .orderBy(DSL.field("incluido_en"), DSL.field("id"))
                .fetch(0, UUID.class);
    }

    /** Las mismas, solo las puestas desde ese momento. */
    public List<UUID> restriccionesNacidasDe(DSLContext dsl, UUID expedienteId, OffsetDateTime desde) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "lista_restriccion_interna")))
                .where(DSL.field("registro_origen_id", UUID.class)
                        .eq(expedienteId)
                        .and(DSL.field("retirado_en", OffsetDateTime.class).isNull())
                        .and(DSL.field("incluido_en", OffsetDateTime.class).ge(desde)))
                .orderBy(DSL.field("incluido_en"), DSL.field("id"))
                .fetch(0, UUID.class);
    }

    // ----------------------------------------------------------- reemplazo

    public UUID proponerReemplazo(
            DSLContext dsl,
            UUID grupoId,
            UUID cupoId,
            UUID registroId,
            UUID salienteId,
            UUID entranteId,
            Dinero deudaAsumida,
            Dinero deudaRetenida,
            boolean conservaTurno,
            String estado,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("cupo_id", UUID.class), cupoId)
                .set(DSL.field("registro_id", UUID.class), registroId)
                .set(DSL.field("participante_saliente_id", UUID.class), salienteId)
                .set(DSL.field("participante_entrante_id", UUID.class), entranteId)
                .set(DSL.field("deuda_asumida_por_entrante", BigDecimal.class), deudaAsumida.monto())
                .set(DSL.field("deuda_retenida_por_saliente", BigDecimal.class), deudaRetenida.monto())
                .set(DSL.field("conserva_orden_de_turno", Boolean.class), conservaTurno)
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("fecha", OffsetDateTime.class), ahora)
                .execute();
        return id;
    }

    /** El grupo al que pertenece un reemplazo; vacio si no existe (quien pregunta responde igual que con uno ajeno). */
    public java.util.Optional<UUID> grupoDelReemplazo(DSLContext dsl, UUID reemplazoId) {
        return dsl.select(DSL.field("grupo_id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                .where(DSL.field("id", UUID.class).eq(reemplazoId))
                .fetchOptional(0, UUID.class);
    }

    /** El grupo de un expediente (la primera fila basta: el grupo no cambia entre sus versiones); vacio si no existe. */
    public java.util.Optional<UUID> grupoDelExpediente(DSLContext dsl, UUID expedienteId) {
        return dsl.select(DSL.field("grupo_id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "registro_incumplimiento")))
                .where(DSL.field("id", UUID.class).eq(expedienteId))
                .limit(1)
                .fetchOptional(0, UUID.class);
    }

    public boolean cambiarEstadoDeReemplazo(DSLContext dsl, UUID id, String desde, String hacia) {
        return dsl.update(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                        .set(DSL.field("estado", String.class), hacia)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).eq(desde)))
                        .execute()
                == 1;
    }

    /** Solo desde un estado previo a ejecutarse: la precondicion va en la escritura. */
    public boolean cancelarReemplazo(DSLContext dsl, UUID id) {
        return dsl.update(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                        .set(DSL.field("estado", String.class), REEMPLAZO_CANCELADO)
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("estado", String.class).in("BUSCANDO", "PROPUESTO", "APROBADO")))
                        .execute()
                == 1;
    }

    public Optional<String> estadoDelReemplazo(DSLContext dsl, UUID id) {
        return dsl.select(DSL.field("estado", String.class))
                .from(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(0, String.class);
    }

    public List<GestionYaIniciada> reemplazosDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("fecha", OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .orderBy(DSL.field("fecha").desc(), DSL.field("id"))
                .limit(50)
                .fetch(f -> new GestionYaIniciada(f.value1(), f.value2(), f.value3()));
    }

    public record Aval(
            UUID id,
            UUID avalistaUsuarioId,
            Dinero montoMaximoAvalado,
            BigDecimal porcentajeResponsabilidad,
            String estado) {}

    public record Restriccion(UUID id, String nivel, OffsetDateTime desde, OffsetDateTime hasta) {}
}
