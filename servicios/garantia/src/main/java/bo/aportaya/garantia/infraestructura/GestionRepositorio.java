package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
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

    // --------------------------------------------------------- restriccion

    /** La restriccion vigente de un usuario, si tiene (R-GAR-05). */
    /**
     * Lo que el deudor tendria que pagar para salir de la lista, una suma por moneda.
     *
     * <p>Una restriccion sin salida es una condena. Quien consulta necesita poder
     * decirle a la persona cuanto es, no solo que no puede entrar a un grupo.
     *
     * <p>Se agrupa por {@code moneda} (B-10): sumar el saldo de una deuda en BOB con el de
     * una en USD da un numero que no es ninguna de las dos deudas (regla 91.1.2). Sin
     * deudas vivas, la lista viene vacia. El orden por moneda hace la respuesta estable.
     */
    public List<Dinero> deudaViva(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT d.moneda, SUM(d.saldo_actual) AS viva
                          FROM garantia.deuda_participante d
                         WHERE d.usuario_id = ? AND d.estado = 'VIGENTE'
                         GROUP BY d.moneda
                         ORDER BY d.moneda
                        """,
                        usuarioId)
                .map(f -> Dinero.de(
                        f.get("viva", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).trim())));
    }

    public Optional<Restriccion> restriccionVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime momento) {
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
                .fetchOptional(f -> new Restriccion(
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

    // ----------------------------------------------------------- reemplazo

    public UUID proponerReemplazo(
            DSLContext dsl,
            UUID grupoId,
            UUID cupoId,
            UUID registroId,
            UUID salienteId,
            UUID entranteId,
            UUID titularEntranteId,
            Dinero deudaAsumida,
            Dinero deudaRetenida,
            boolean conservaTurno,
            String estado,
            UUID propuestoPor,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "reemplazo_participante")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("cupo_id", UUID.class), cupoId)
                .set(DSL.field("registro_id", UUID.class), registroId)
                .set(DSL.field("participante_saliente_id", UUID.class), salienteId)
                .set(DSL.field("participante_entrante_id", UUID.class), entranteId)
                .set(DSL.field("titular_entrante_id", UUID.class), titularEntranteId)
                .set(DSL.field("deuda_asumida_por_entrante", BigDecimal.class), deudaAsumida.monto())
                .set(DSL.field("deuda_retenida_por_saliente", BigDecimal.class), deudaRetenida.monto())
                .set(DSL.field("conserva_orden_de_turno", Boolean.class), conservaTurno)
                .set(DSL.field("propuesto_por", UUID.class), propuestoPor)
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

    /** El cupo de quien no pago, segun su expediente. Vacio: el expediente no lo dice, y entonces no se reemplaza. */
    public java.util.Optional<UUID> cupoDelExpediente(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(
                        "SELECT cupo_id FROM garantia.registro_incumplimiento WHERE id = ?::uuid AND cupo_id IS NOT NULL",
                        expedienteId)
                .map(f -> f.get("cupo_id", UUID.class));
    }

    /** {@code propuestoPor} o {@code titularEntranteId} nulos: de antes de que se guardaran, o todavia sin candidato. */
    public record Reemplazo(
            UUID id, UUID expedienteId, String estado, UUID propuestoPor, UUID aprobadoPor, UUID titularEntranteId) {}

    private static final String REEMPLAZO =
            """
            SELECT id, registro_id, estado, propuesto_por, aprobado_por, titular_entrante_id
              FROM garantia.reemplazo_participante
            """;

    public java.util.Optional<Reemplazo> reemplazo(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(REEMPLAZO + " WHERE id = ?::uuid", id).map(GestionRepositorio::aReemplazo);
    }

    /** El que esta en curso o ya se ejecuto; los fallidos no cuentan. */
    public java.util.Optional<Reemplazo> ultimoReemplazo(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(
                        REEMPLAZO
                                + " WHERE registro_id = ?::uuid AND estado <> 'FALLIDO' ORDER BY fecha DESC, id DESC LIMIT 1",
                        expedienteId)
                .map(GestionRepositorio::aReemplazo);
    }

    private static Reemplazo aReemplazo(org.jooq.Record f) {
        return new Reemplazo(
                f.get("id", UUID.class),
                f.get("registro_id", UUID.class),
                f.get("estado", String.class),
                f.get("propuesto_por", UUID.class),
                f.get("aprobado_por", UUID.class),
                f.get("titular_entrante_id", UUID.class));
    }

    public boolean descartarReemplazo(DSLContext dsl, UUID id) {
        return dsl.execute(
                        """
                        UPDATE garantia.reemplazo_participante SET estado = 'FALLIDO'
                         WHERE id = ?::uuid AND estado IN ('BUSCANDO', 'PROPUESTO', 'APROBADO')
                        """,
                        id)
                == 1;
    }

    /** La precondicion va en la escritura (y la base la repite, R-GAR-22): propuesto, y por otra persona. */
    public boolean aprobarReemplazo(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE garantia.reemplazo_participante
                           SET estado = 'APROBADO', aprobado_por = ?::uuid, aprobado_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'PROPUESTO' AND propuesto_por <> ?::uuid
                        """,
                        quien,
                        ahora,
                        id,
                        quien)
                == 1;
    }

    public boolean ejecutarReemplazo(DSLContext dsl, UUID id, UUID quien) {
        return dsl.execute(
                        """
                        UPDATE garantia.reemplazo_participante SET estado = 'EJECUTADO', ejecutado_por = ?::uuid
                         WHERE id = ?::uuid AND estado = 'APROBADO' AND propuesto_por <> ?::uuid AND aprobado_por <> ?::uuid
                        """,
                        quien,
                        id,
                        quien,
                        quien)
                == 1;
    }

    public record Aval(
            UUID id,
            UUID avalistaUsuarioId,
            Dinero montoMaximoAvalado,
            BigDecimal porcentajeResponsabilidad,
            String estado) {}

    public record Restriccion(UUID id, String nivel, OffsetDateTime desde, OffsetDateTime hasta) {}
}
