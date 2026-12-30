package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.AvisoDeRestitucion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** CU-245 · a quien se le aviso que debe por un reverso, y su reclamo. Una fila por reverso y persona (R-BIL-64). */
@Repository
public class AvisosDeRestitucionRepositorio {

    /** {@code true} si recien ahora se anota que hay que avisarle. */
    public boolean anotar(DSLContext dsl, UUID reversoId, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.aviso_de_restitucion
                            (id, reverso_transaccion_id, usuario_id, pedido_en)
                        VALUES (gen_random_uuid(), ?, ?, ?::timestamptz)
                        ON CONFLICT (reverso_transaccion_id, usuario_id) DO NOTHING
                        """,
                        reversoId,
                        usuarioId,
                        ahora)
                == 1;
    }

    /**
     * Deja anotado que a esa persona se le aviso (o ya se le habia avisado) tambien como representante de ese negocio. Un
     * reclamo ya resuelto no se toca.
     */
    public void representa(DSLContext dsl, UUID reversoId, UUID usuarioId, UUID socioId) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.aviso_de_restitucion
                   SET socios_representados = array_append(COALESCE(socios_representados, '{}'), ?::uuid)
                 WHERE reverso_transaccion_id = ? AND usuario_id = ?
                   AND NOT (?::uuid = ANY (COALESCE(socios_representados, '{}')))
                   AND COALESCE(estado_del_reclamo, 'ABIERTO') = 'ABIERTO'
                """,
                socioId,
                reversoId,
                usuarioId,
                socioId);
    }

    /** Solo la primera confirmacion vale: repetida o de alguien a quien no se le pidio aviso, no cambia nada. */
    public boolean guardado(
            DSLContext dsl, UUID reversoId, UUID usuarioId, OffsetDateTime guardadoEn, OffsetDateTime fechaLimite) {
        return dsl.execute(
                        """
                        UPDATE nucleo_financiero.aviso_de_restitucion
                           SET guardado_en = ?::timestamptz, fecha_limite = ?::timestamptz
                         WHERE reverso_transaccion_id = ? AND usuario_id = ? AND guardado_en IS NULL
                        """,
                        guardadoEn,
                        fechaLimite,
                        reversoId,
                        usuarioId)
                == 1;
    }

    public List<AvisoDeRestitucion> delReverso(DSLContext dsl, UUID reversoId) {
        return dsl.fetch(
                        """
                        SELECT * FROM nucleo_financiero.aviso_de_restitucion
                         WHERE reverso_transaccion_id = ? ORDER BY pedido_en, id
                        """,
                        reversoId)
                .map(AvisosDeRestitucionRepositorio::leer);
    }

    /** Los avisos ya guardados de esa persona, del mas nuevo al mas viejo. */
    public List<AvisoDeRestitucion> guardadosDe(DSLContext dsl, UUID usuarioId, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM nucleo_financiero.aviso_de_restitucion
                         WHERE usuario_id = ? AND guardado_en IS NOT NULL ORDER BY pedido_en DESC, id LIMIT ?
                        """,
                        usuarioId,
                        limite)
                .map(AvisosDeRestitucionRepositorio::leer);
    }

    /** El negocio u organizacion duenio de esa billetera, si es de uno: a sus representantes hay que avisarles. */
    public Optional<UUID> negocioDe(DSLContext dsl, UUID cuentaId) {
        return dsl.fetchOptional(
                        "SELECT socio_comercial_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuentaId)
                .map(f -> f.get(0, UUID.class));
    }

    public Optional<AvisoDeRestitucion> ver(DSLContext dsl, UUID avisoId) {
        return dsl.fetchOptional("SELECT * FROM nucleo_financiero.aviso_de_restitucion WHERE id = ?", avisoId)
                .map(AvisosDeRestitucionRepositorio::leer);
    }

    public boolean reclamar(DSLContext dsl, UUID avisoId, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE nucleo_financiero.aviso_de_restitucion
                           SET estado_del_reclamo = 'ABIERTO', reclamo_motivo = ?, reclamado_en = ?::timestamptz
                         WHERE id = ? AND estado_del_reclamo IS NULL AND fecha_limite >= ?::timestamptz
                        """,
                        motivo,
                        ahora,
                        avisoId,
                        ahora)
                == 1;
    }

    public boolean resolver(
            DSLContext dsl, UUID avisoId, String estado, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE nucleo_financiero.aviso_de_restitucion
                           SET estado_del_reclamo = ?, resuelto_por = ?, resuelto_en = ?::timestamptz,
                               motivo_de_la_resolucion = ?
                         WHERE id = ? AND estado_del_reclamo = 'ABIERTO'
                        """,
                        estado,
                        quien,
                        ahora,
                        motivo,
                        avisoId)
                == 1;
    }

    private static AvisoDeRestitucion leer(Record f) {
        return new AvisoDeRestitucion(
                f.get("id", UUID.class),
                f.get("reverso_transaccion_id", UUID.class),
                f.get("usuario_id", UUID.class),
                Optional.ofNullable(f.get("fecha_limite", OffsetDateTime.class)),
                Optional.ofNullable(f.get("estado_del_reclamo", String.class)),
                Optional.ofNullable(f.get("reclamo_motivo", String.class)),
                Optional.ofNullable(f.get("reclamado_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("socios_representados", UUID[].class))
                        .map(Set::of)
                        .orElse(Set.of()));
    }
}
