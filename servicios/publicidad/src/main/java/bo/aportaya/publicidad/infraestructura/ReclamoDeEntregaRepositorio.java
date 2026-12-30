package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * CU-162 · el reclamo de entrega es parte de su compra: uno por compra. Cada escritura lleva su precondicion, asi que
 * repetir un pedido o un evento no cambia nada.
 */
@Repository
public class ReclamoDeEntregaRepositorio {

    public record Reclamo(
            UUID compraId,
            UUID id,
            String motivo,
            UUID abiertoPor,
            Optional<OffsetDateTime> responderHasta,
            Optional<String> decision,
            Optional<OffsetDateTime> terminadoEn,
            OffsetDateTime abiertoEn,
            Optional<String> respuesta,
            Optional<OffsetDateTime> respondidoEn) {

        /** Lo que ve quien compro. Solo vale para un reclamo ya congelado. */
        public ReclamoDeCompra paraQuienCompro() {
            return ReclamoDeCompra.de(id, abiertoEn, responderHasta.orElseThrow(), decision, terminadoEn, respondidoEn);
        }
    }

    public Optional<Reclamo> ver(DSLContext dsl, UUID compraId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT id, reclamo_id, reclamo_motivo, reclamo_abierto_por, reclamo_responder_hasta,
                               reclamo_decision, reclamo_terminado_en, reclamo_abierto_en, reclamo_respuesta,
                               reclamo_respondido_en
                          FROM publicidad.compra_a_aliado WHERE id = ?::uuid AND reclamo_id IS NOT NULL
                        """,
                        compraId))
                .map(ReclamoDeEntregaRepositorio::leer);
    }

    /** Solo sobre una compra retenida que nadie pidio cancelar. */
    public boolean anotar(
            DSLContext dsl, UUID compraId, UUID reclamoId, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET reclamo_id = ?::uuid, reclamo_motivo = ?, reclamo_abierto_por = ?::uuid,
                               reclamo_abierto_en = ?::timestamptz, actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND estado = 'RETENIDA' AND cancelacion_pedida_en IS NULL
                           AND reclamo_id IS NULL
                        """,
                        reclamoId,
                        motivo,
                        quien,
                        ahora,
                        ahora,
                        compraId)
                == 1;
    }

    /** El nucleo ya congelo: recien aca existe para los demas. Verdadero una sola vez. */
    public boolean congelado(DSLContext dsl, UUID compraId, OffsetDateTime responderHasta) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET reclamo_responder_hasta = ?::timestamptz
                         WHERE id = ?::uuid AND reclamo_id IS NOT NULL AND reclamo_responder_hasta IS NULL
                           AND reclamo_terminado_en IS NULL
                        """,
                        responderHasta,
                        compraId)
                == 1;
    }

    /** El nucleo dijo que no: el reclamo nunca existio. */
    public void retirar(DSLContext dsl, UUID compraId) {
        dsl.execute(
                """
                UPDATE publicidad.compra_a_aliado
                   SET reclamo_id = NULL, reclamo_motivo = NULL, reclamo_abierto_por = NULL, reclamo_abierto_en = NULL
                 WHERE id = ?::uuid AND reclamo_responder_hasta IS NULL AND reclamo_decision IS NULL
                   AND reclamo_terminado_en IS NULL
                """,
                compraId);
    }

    /** Una sola respuesta, y solo mientras nadie decidio ni se entrego con el codigo. */
    public boolean responder(DSLContext dsl, UUID compraId, String texto, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado
                           SET reclamo_respuesta = ?, reclamo_respondido_en = ?::timestamptz,
                               actualizada_en = ?::timestamptz
                         WHERE id = ?::uuid AND reclamo_responder_hasta IS NOT NULL AND reclamo_respondido_en IS NULL
                           AND reclamo_decision IS NULL AND reclamo_terminado_en IS NULL
                        """,
                        texto,
                        ahora,
                        ahora,
                        compraId)
                == 1;
    }

    /**
     * Falso si ese reclamo no es el de la compra, ya tiene la decision contraria o termino sin decision (gano el
     * codigo): un reclamo terminado no recibe una decision nueva.
     */
    public boolean decidir(DSLContext dsl, UUID compraId, UUID reclamoId, String decision) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET reclamo_decision = ?
                         WHERE id = ?::uuid AND reclamo_id = ?::uuid
                           AND (reclamo_decision = ? OR (reclamo_decision IS NULL AND reclamo_terminado_en IS NULL))
                        """,
                        decision,
                        compraId,
                        reclamoId,
                        decision)
                == 1;
    }

    /** Verdadero una sola vez: quien lo consigue avisa. */
    public boolean terminar(DSLContext dsl, UUID compraId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET reclamo_terminado_en = ?::timestamptz
                         WHERE id = ?::uuid AND reclamo_id IS NOT NULL AND reclamo_terminado_en IS NULL
                        """,
                        ahora,
                        compraId)
                == 1;
    }

    /** Lo que quedo a medias: sin saber si se congelo, o decidido y sin ejecutar. */
    public List<UUID> aMedias(DSLContext dsl, OffsetDateTime antesDe, int tope) {
        return dsl.fetch(
                        """
                        SELECT id FROM publicidad.compra_a_aliado
                         WHERE reclamo_id IS NOT NULL AND reclamo_terminado_en IS NULL
                           AND (reclamo_decision IS NOT NULL
                                OR (reclamo_responder_hasta IS NULL AND reclamo_abierto_en < ?::timestamptz))
                         ORDER BY actualizada_en, id
                         LIMIT ?
                        """,
                        antesDe,
                        tope)
                .map(f -> f.get("id", UUID.class));
    }

    /** {@code catalogo.dia_no_habil} (ADR-029), solo los de alcance nacional y de plataforma. */
    public List<LocalDate> noHabiles(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetch(
                        """
                        SELECT fecha FROM catalogo.dia_no_habil
                         WHERE fecha BETWEEN ?::date AND ?::date AND grupo_id IS NULL
                           AND alcance IN ('NACIONAL', 'PLATAFORMA')
                        """,
                        desde,
                        hasta)
                .map(f -> f.get("fecha", LocalDate.class));
    }

    /** Un anio sin un solo dia cargado no es un anio sin feriados: es un calendario que falta. */
    public boolean hayCalendario(DSLContext dsl, int anio) {
        return dsl.fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM catalogo.dia_no_habil WHERE fecha BETWEEN ?::date AND ?::date)",
                        LocalDate.of(anio, 1, 1),
                        LocalDate.of(anio, 12, 31))
                .get(0, Boolean.class);
    }

    private static Reclamo leer(Record f) {
        return new Reclamo(
                f.get("id", UUID.class),
                f.get("reclamo_id", UUID.class),
                f.get("reclamo_motivo", String.class),
                f.get("reclamo_abierto_por", UUID.class),
                Optional.ofNullable(f.get("reclamo_responder_hasta", OffsetDateTime.class)),
                Optional.ofNullable(f.get("reclamo_decision", String.class)),
                Optional.ofNullable(f.get("reclamo_terminado_en", OffsetDateTime.class)),
                f.get("reclamo_abierto_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("reclamo_respuesta", String.class)),
                Optional.ofNullable(f.get("reclamo_respondido_en", OffsetDateTime.class)));
    }
}
