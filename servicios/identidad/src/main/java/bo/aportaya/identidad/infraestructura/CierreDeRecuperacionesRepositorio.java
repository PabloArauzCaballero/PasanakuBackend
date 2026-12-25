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
                        "usuario_id = ? AND (frenada_en > ?::timestamptz"
                                + " OR (en_vivo_desde > ?::timestamptz AND NOT en_vivo_heredado))",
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

    /** Los de revision en vivo que pasaron el plazo sin que el equipo los resuelva, si hoy no se aviso todavia. */
    public List<SinResolver> escalar(DSLContext dsl, OffsetDateTime antesDe, OffsetDateTime ahora) {
        return dsl.fetch(
                        """
                        UPDATE identidad.recuperacion_asistida SET escalada_en = ?::timestamptz
                        WHERE en_vivo_desde IS NOT NULL AND NOT en_vivo_heredado AND estado IN ('EN_REVISION','VERIFICADA')
                          AND GREATEST(enviada_en, en_vivo_desde) < ?::timestamptz
                          AND (escalada_en IS NULL OR escalada_en <= ?::timestamptz - interval '1 day')
                        RETURNING id, usuario_id, GREATEST(enviada_en, en_vivo_desde) AS desde
                        """,
                        ahora,
                        antesDe,
                        ahora)
                .map(f -> new SinResolver(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("desde", OffsetDateTime.class)));
    }

    public record SinResolver(UUID pedidoId, UUID usuarioId, OffsetDateTime desde) {}

    /** Quien supervisa: el personal vigente que puede aprobar, y el oficial de cumplimiento. */
    public List<UUID> supervisores(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.fetch(
                        """
                        SELECT DISTINCT a.usuario_id FROM identidad.asignacion_rol a
                        JOIN identidad.rol r ON r.id = a.rol_id JOIN identidad.usuario u ON u.id = a.usuario_id
                        WHERE a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > ?::timestamptz)
                          AND u.estado = 'ACTIVO' AND (r.codigo = 'OFICIAL_CUMPLIMIENTO' OR EXISTS (
                              SELECT 1 FROM identidad.rol_permiso rp JOIN identidad.permiso p ON p.id = rp.permiso_id
                              WHERE rp.rol_id = r.id AND p.codigo = 'RECUPERACION_PERSONA_APROBAR'
                                AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > ?::timestamptz)))
                        ORDER BY 1 LIMIT 50
                        """,
                        ahora,
                        ahora)
                .getValues(0, UUID.class);
    }

    /** Se resolvio la cuenta (se recupero, o el equipo dijo que no en vivo): los demas pedidos sin terminar se cierran. */
    public void cerrarLosDemas(DSLContext dsl, UUID usuarioId, UUID salvoEste) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'VENCIDA'
                WHERE usuario_id = ? AND id <> ?
                  AND estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES','EN_REVISION','VERIFICADA')
                """,
                usuarioId,
                salvoEste);
    }

    /** Un rechazo en vivo cierra la via sin sesion de esa cuenta, hasta que el equipo ve a la duena y la reabre. */
    public boolean viaCerrada(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.recuperacion_asistida")
                .where(
                        "usuario_id = ? AND estado = 'RECHAZADA' AND en_vivo_desde IS NOT NULL"
                                + " AND canal_reabierto_en IS NULL",
                        usuarioId));
    }

    public boolean reabrirVia(DSLContext dsl, UUID usuarioId, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET canal_reabierto_en = ?::timestamptz, canal_reabierto_por = ?
                        WHERE usuario_id = ? AND estado = 'RECHAZADA' AND en_vivo_desde IS NOT NULL
                          AND canal_reabierto_en IS NULL
                        """,
                        ahora,
                        quien,
                        usuarioId)
                > 0;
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

    /**
     * Los que nadie siguio quedan vencidos. El que una sesion de la cuenta mando a revision en vivo, no: lo cierra el equipo.
     * El que nacio exigiendola por herencia si vence: nadie de la cuenta lo toco, y si no un extrano llenaria la bandeja.
     */
    public int vencer(DSLContext dsl, OffsetDateTime antesDe) {
        return dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET estado = 'VENCIDA'
                WHERE (estado IN ('CORREO_POR_CONFIRMAR','FOTOS_PENDIENTES') AND solicitada_en < ?::timestamptz)
                   OR (estado IN ('EN_REVISION','VERIFICADA')
                       AND (en_vivo_desde IS NULL OR en_vivo_heredado) AND enviada_en < ?::timestamptz)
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
