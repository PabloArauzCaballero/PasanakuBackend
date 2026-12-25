package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Las dos firmas de una recuperacion asistida (CU-09 §4b). Que sean de dos personas distintas, y ninguna la duena, lo exige
 * tambien la base (R-SEG-30). La bandeja solo ve pedidos que coinciden con una cuenta y ya se mandaron a revision.
 */
@Component
public class FirmasDeRecuperacionRepositorio {

    private static final String SELECCION =
            """
            SELECT r.*, u.nombres, u.apellidos,
                   EXISTS (SELECT 1 FROM identidad.usuario o WHERE lower(o.correo) = r.correo_nuevo AND o.id <> r.usuario_id)
                       AS correo_ajeno,
                   (SELECT count(*)::int FROM identidad.recuperacion_asistida f
                     WHERE f.usuario_id = r.usuario_id AND f.estado = 'FRENADA') AS veces_frenada,
                   (SELECT count(*)::int FROM identidad.recuperacion_asistida v
                     WHERE v.usuario_id = r.usuario_id AND v.id <> r.id
                       AND v.estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')) AS otros_vivos
              FROM identidad.recuperacion_asistida r JOIN identidad.usuario u ON u.id = r.usuario_id
             WHERE r.enviada_en IS NOT NULL
            """;

    /** Lo que hace falta para decidir, con el candado de la fila tomado. */
    public record ParaDecidir(
            UUID usuarioId, String estado, UUID verificadaPor, UUID aprobadaPor, boolean correoAjeno, boolean enVivo) {}

    public Optional<ParaDecidir> paraDecidir(DSLContext dsl, UUID id) {
        if (dsl.fetchOptional("SELECT id FROM identidad.recuperacion_asistida WHERE id = ? FOR UPDATE", id)
                .isEmpty()) {
            return Optional.empty();
        }
        return dsl.fetchOptional(SELECCION + " AND r.id = ?", id)
                .map(f -> new ParaDecidir(
                        f.get("usuario_id", UUID.class),
                        f.get("estado", String.class),
                        f.get("verificada_por", UUID.class),
                        f.get("aprobada_por", UUID.class),
                        f.get("correo_ajeno", Boolean.class),
                        f.get("en_vivo_desde") != null));
    }

    public Optional<RecuperacionAsistida> porId(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(SELECCION + " AND r.id = ?", id).map(FirmasDeRecuperacionRepositorio::salida);
    }

    public List<RecuperacionAsistida> listar(
            DSLContext dsl, String estado, int limite, OffsetDateTime antesDe, UUID antesDeId) {
        return dsl.fetch(
                        SELECCION
                                + """
                                 AND (?::text IS NULL OR r.estado = ?::text)
                                 AND (?::timestamptz IS NULL OR (r.enviada_en, r.id) < (?::timestamptz, ?::uuid))
                                 ORDER BY r.enviada_en DESC, r.id DESC LIMIT ?
                                """,
                        estado,
                        estado,
                        antesDe,
                        antesDe,
                        antesDeId == null ? new UUID(0, 0) : antesDeId,
                        limite)
                .map(FirmasDeRecuperacionRepositorio::salida);
    }

    /** De quien es el pedido, sin candado: hace falta para tomar primero el de la persona. */
    public Optional<UUID> personaDe(DSLContext dsl, UUID id) {
        return dsl.fetchOptional("SELECT usuario_id FROM identidad.recuperacion_asistida WHERE id = ?", id)
                .map(f -> f.get("usuario_id", UUID.class));
    }

    /** El pedido de la misma persona que ya paso la verificacion y sigue en pie, si hay uno. */
    public Optional<UUID> otroEnCurso(DSLContext dsl, UUID usuarioId, UUID salvoEste) {
        return dsl.fetchOptional(
                        """
                        SELECT id FROM identidad.recuperacion_asistida
                        WHERE usuario_id = ? AND id <> ? AND estado IN ('VERIFICADA','APROBADA','EMITIDA')
                        """,
                        usuarioId,
                        salvoEste)
                .map(f -> f.get("id", UUID.class));
    }

    /** La clave de la foto, con la cuenta de quien es: cada lectura deja su rastro. */
    public Optional<Foto> foto(DSLContext dsl, UUID id, String cara) {
        String columna = "clave_" + cara.toLowerCase(java.util.Locale.ROOT);
        return dsl.fetchOptional(SELECCION + " AND r.id = ?", id)
                .filter(f -> f.get(columna) != null)
                .map(f -> new Foto(f.get("usuario_id", UUID.class), f.get(columna, String.class)));
    }

    public record Foto(UUID usuarioId, String clave) {}

    public boolean verificar(DSLContext dsl, UUID id, UUID quien, String motivo, boolean enVivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'VERIFICADA', verificada_por = ?,
                        verificada_en = ?::timestamptz, motivo_verificacion = ?, verificada_en_vivo = ? WHERE id = ? AND estado = 'EN_REVISION'
                        """,
                        quien,
                        ahora,
                        motivo,
                        enVivo,
                        id)
                == 1;
    }

    public boolean aprobar(
            DSLContext dsl,
            UUID id,
            UUID quien,
            String motivo,
            boolean enVivo,
            OffsetDateTime ahora,
            OffsetDateTime esperaHasta) {
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'APROBADA', aprobada_por = ?,
                        aprobada_en = ?::timestamptz, motivo_aprobacion = ?, espera_hasta = ?::timestamptz,
                        aprobada_en_vivo = ?
                        WHERE id = ? AND estado = 'VERIFICADA' AND verificada_por <> ?
                        """,
                        quien,
                        ahora,
                        motivo,
                        esperaHasta,
                        enVivo,
                        id,
                        quien)
                == 1;
    }

    /** Tambien lo ya aprobado, mientras no se uso: negar no necesita dos personas. Muere el codigo que hubiera salido. */
    public boolean rechazar(DSLContext dsl, UUID id, UUID quien, String motivo, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'EL_EQUIPO_LO_RECHAZO'
                WHERE estado IN ('EMITIDO','ENVIADO') AND id IN (
                      SELECT token_id FROM identidad.recuperacion_asistida WHERE id = ? AND estado = 'EMITIDA')
                """,
                ahora,
                id);
        return dsl.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'RECHAZADA', rechazada_por = ?,
                        rechazada_en = ?::timestamptz, motivo_rechazo = ?
                        WHERE id = ? AND estado IN ('EN_REVISION','VERIFICADA','APROBADA','EMITIDA')
                        """,
                        quien,
                        ahora,
                        motivo,
                        id)
                == 1;
    }

    private static RecuperacionAsistida salida(Record f) {
        return new RecuperacionAsistida(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("nombres", String.class),
                        f.get("apellidos", String.class),
                        RecuperacionAsistida.EstadoEnum.fromValue(f.get("estado", String.class)),
                        f.get("enviada_en", OffsetDateTime.class),
                        f.get("correo_ajeno", Boolean.class),
                        f.get("perdio_autenticador", Boolean.class),
                        f.get("veces_frenada", Integer.class),
                        f.get("otros_vivos", Integer.class))
                .verificadaPor(f.get("verificada_por", UUID.class))
                .verificadaEn(f.get("verificada_en", OffsetDateTime.class))
                .motivoVerificacion(f.get("motivo_verificacion", String.class))
                .aprobadaPor(f.get("aprobada_por", UUID.class))
                .aprobadaEn(f.get("aprobada_en", OffsetDateTime.class))
                .motivoAprobacion(f.get("motivo_aprobacion", String.class))
                .rechazadaPor(f.get("rechazada_por", UUID.class))
                .rechazadaEn(f.get("rechazada_en", OffsetDateTime.class))
                .motivoRechazo(f.get("motivo_rechazo", String.class))
                .esperaHasta(f.get("espera_hasta", OffsetDateTime.class))
                .enVivoDesde(f.get("en_vivo_desde", OffsetDateTime.class))
                .viaCerrada("RECHAZADA".equals(f.get("estado", String.class))
                        && f.get("en_vivo_desde") != null
                        && f.get("canal_reabierto_en") == null)
                .fueraDePlazo(f.get("escalada_en") != null)
                // Solo entonces hace falta: hay que poder escribirle para verla en vivo.
                .correoDeContacto(f.get("en_vivo_desde") == null ? null : f.get("correo_nuevo", String.class));
    }
}
