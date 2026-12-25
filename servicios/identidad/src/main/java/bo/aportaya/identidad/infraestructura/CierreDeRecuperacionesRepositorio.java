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
                        WHERE usuario_id = ? AND estado IN ('APROBADA','EMITIDA')
                        """,
                        usuarioId)
                .map(fila -> fila.get("hasta", OffsetDateTime.class));
    }

    /** La duena dice que no fue ella: se frena todo pedido vivo y muere el codigo que hubiera salido. */
    public List<UUID> frenar(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'LA_DUENA_LO_FRENO'
                WHERE estado IN ('EMITIDO','ENVIADO') AND id IN (
                      SELECT token_id FROM identidad.recuperacion_asistida WHERE usuario_id = ? AND estado = 'EMITIDA')
                """,
                ahora,
                usuarioId);
        return dsl.fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'FRENADA', frenada_en = ?::timestamptz
                        WHERE usuario_id = ? AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                        RETURNING id
                        """,
                        ahora,
                        usuarioId)
                .getValues("id", UUID.class);
    }

    /** Los que nadie siguio quedan vencidos. */
    public int vencer(DSLContext dsl, OffsetDateTime antesDe) {
        return dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'VENCIDA'
                WHERE (estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES') AND solicitada_en < ?::timestamptz)
                   OR (estado IN ('EN_REVISION','VERIFICADA') AND enviada_en < ?::timestamptz)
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
    public List<String> fotosParaDarDeBaja(DSLContext dsl, OffsetDateTime terminadasAntesDe, OffsetDateTime ahora) {
        return dsl
                .fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET fotos_de_baja_en = ?::timestamptz
                        WHERE fotos_de_baja_en IS NULL
                          AND (clave_anverso IS NOT NULL OR clave_reverso IS NOT NULL OR clave_selfie IS NOT NULL)
                          AND (estado = 'VENCIDA' OR (estado IN ('RECHAZADA','FRENADA','COMPLETADA')
                               AND COALESCE(completada_en, frenada_en, rechazada_en) < ?::timestamptz))
                        RETURNING clave_anverso, clave_reverso, clave_selfie
                        """,
                        ahora,
                        terminadasAntesDe)
                .stream()
                .flatMap(f -> java.util.stream.Stream.of("clave_anverso", "clave_reverso", "clave_selfie")
                        .map(c -> f.get(c, String.class)))
                .filter(java.util.Objects::nonNull)
                .toList();
    }
}
