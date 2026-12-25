package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Como termina una recuperacion asistida que no se completa (CU-09 §4b): la duena la frena o vence; y la baja de sus fotos. */
@Component
public class CierreDeRecuperacionesRepositorio {

    /** Desde cuando podria entrar quien esta recuperando esta cuenta. Vacio si nadie. */
    public Optional<OffsetDateTime> enEspera(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT min(espera_hasta) AS hasta FROM identidad.recuperacion_asistida
                        WHERE usuario_id = ? AND estado IN ('APROBADA','EMITIDA') AND en_vivo_desde IS NULL
                        """,
                        usuarioId)
                .map(fila -> fila.get("hasta", OffsetDateTime.class));
    }

    /** Si ya se freno uno, o hay uno en revision en vivo: el proximo freno no cancela, lo pasa al equipo. */
    public boolean yaSeUsoElFreno(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where(
                        "usuario_id = ? AND (frenada_en > ?::timestamptz OR en_vivo_desde > ?::timestamptz)",
                        usuarioId,
                        desde,
                        desde));
    }

    /**
     * Segundo freno: el pedido vuelve a revision sin las firmas que tenia (quedan en la bitacora) y desde aca exige que las
     * dos personas comprueben la identidad en vivo. Muere el codigo que hubiera salido.
     */
    public List<UUID> pasarARevisionEnVivo(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        invalidarCodigos(dsl, usuarioId, ahora);
        return dsl.fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'EN_REVISION', en_vivo_desde = ?::timestamptz,
                        verificada_por = NULL, verificada_en = NULL, motivo_verificacion = NULL, aprobada_por = NULL,
                        aprobada_en = NULL, motivo_aprobacion = NULL, espera_hasta = NULL, token_id = NULL, emitida_en = NULL
                        WHERE usuario_id = ? AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                          AND en_vivo_desde IS NULL
                        RETURNING id
                        """,
                        ahora,
                        usuarioId)
                .getValues("id", UUID.class);
    }

    /** Hasta cuando puede durar la revision en vivo de esta cuenta, si hay una: mientras tanto no sale plata. */
    public Optional<OffsetDateTime> revisionEnVivoHasta(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT max(GREATEST(enviada_en, en_vivo_desde, espera_hasta)) + interval '7 days' AS hasta
                        FROM identidad.recuperacion_asistida WHERE usuario_id = ? AND en_vivo_desde IS NOT NULL
                          AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                        """,
                        usuarioId)
                .map(fila -> fila.get("hasta", OffsetDateTime.class));
    }

    /** Primer freno: se cancela todo pedido vivo y muere el codigo que hubiera salido. */
    public List<UUID> frenar(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        invalidarCodigos(dsl, usuarioId, ahora);
        return dsl.fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'FRENADA', frenada_en = ?::timestamptz
                        WHERE usuario_id = ? AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                          AND en_vivo_desde IS NULL
                        RETURNING id
                        """,
                        ahora,
                        usuarioId)
                .getValues("id", UUID.class);
    }

    private static void invalidarCodigos(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'LA_DUENA_LO_FRENO'
                WHERE estado IN ('EMITIDO','ENVIADO') AND id IN (
                      SELECT token_id FROM identidad.recuperacion_asistida WHERE usuario_id = ? AND estado = 'EMITIDA')
                """,
                ahora,
                usuarioId);
    }

    /** Los que nadie siguio quedan vencidos. */
    public int vencer(DSLContext dsl, OffsetDateTime antesDe) {
        return dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'VENCIDA'
                WHERE (estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES') AND solicitada_en < ?::timestamptz)
                   OR (estado IN ('EN_REVISION','VERIFICADA') AND GREATEST(enviada_en, en_vivo_desde) < ?::timestamptz)
                   OR (estado IN ('APROBADA','EMITIDA') AND espera_hasta < ?::timestamptz)
                """,
                antesDe,
                antesDe,
                antesDe);
    }

    /**
     * Las fotos que ya no hacen falta: las de un pedido vencido, enseguida; las de uno que termino de otra forma, cuando se
     * cumple el plazo de conservacion (son la prueba de por que se decidio asi).
     */
    public List<Fotos> fotosParaDarDeBaja(DSLContext dsl, OffsetDateTime terminadasAntesDe) {
        return dsl.fetch(
                        """
                        SELECT id, clave_anverso, clave_reverso, clave_selfie FROM identidad.recuperacion_asistida
                        WHERE fotos_de_baja_en IS NULL
                          AND (clave_anverso IS NOT NULL OR clave_reverso IS NOT NULL OR clave_selfie IS NOT NULL)
                          AND (estado = 'VENCIDA' OR (estado IN ('RECHAZADA','FRENADA','COMPLETADA')
                               AND COALESCE(completada_en, frenada_en, rechazada_en) < ?::timestamptz))
                        ORDER BY solicitada_en, id
                        """,
                        terminadasAntesDe)
                .map(f -> new Fotos(
                        f.get("id", UUID.class),
                        java.util.stream.Stream.of("clave_anverso", "clave_reverso", "clave_selfie")
                                .map(c -> f.get(c, String.class))
                                .filter(java.util.Objects::nonNull)
                                .toList()));
    }

    /** Las claves de las fotos de un pedido terminado. */
    public record Fotos(UUID pedidoId, List<String> claves) {}

    /** Recien cuando el almacen confirmo todas: si fallo alguna, el proximo trabajo lo intenta de nuevo. */
    public void anotarFotosDeBaja(DSLContext dsl, UUID pedidoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET fotos_de_baja_en = ?::timestamptz
                WHERE id = ? AND fotos_de_baja_en IS NULL
                """,
                ahora,
                pedidoId);
    }
}
