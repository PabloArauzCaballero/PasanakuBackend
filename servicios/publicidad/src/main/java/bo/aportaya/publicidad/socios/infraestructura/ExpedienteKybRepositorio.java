package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.NuevoSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Resumen;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code socio_comercial} + {@code expediente_kyb_socio} (CU-143). Cada cambio de estado lleva su precondicion en la
 * escritura (regla 96.3.2): resolver solo toca un expediente no resuelto y abierto por OTRA persona; activar solo un socio
 * POSTULADO. La base lo vuelve a exigir (R-PUB-12: CHECK de aprobado y de cuatro ojos, trigger de activacion).
 */
@Component
public class ExpedienteKybRepositorio {

    private static final String FICHA =
            """
            SELECT s.id AS socio_id, s.razon_social, s.numero_documento, s.matricula_seprec, s.domicilio_legal,
                   s.estado AS estado_socio, s.representante_legal_id, e.id AS expediente_id, e.estado, e.cribado_id,
                   e.resultado_cribado, e.kyc_representante_aprobado, e.motivo_decision, e.abierto_por, e.resuelto_en,
                   e.creado_en, COALESCE(e.version, 0) AS version, s.rubro, s.email_contacto, s.telefono_contacto
              FROM publicidad.expediente_kyb_socio e
              JOIN publicidad.socio_comercial s ON s.id = e.socio_comercial_id
            """;

    public void abrir(DSLContext dsl, NuevoSocio n, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.socio_comercial
                    (id, razon_social, numero_documento, rubro, email_contacto, telefono_contacto, matricula_seprec,
                     domicilio_legal, estado, creado_en)
                VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?, 'POSTULADO', ?::timestamptz)
                """,
                n.socioId(),
                n.razonSocial(),
                n.nit(),
                n.rubro(),
                n.emailContacto(),
                n.telefonoContacto(),
                n.matriculaSeprec(),
                n.domicilioLegal(),
                ahora);
        dsl.execute(
                """
                INSERT INTO publicidad.expediente_kyb_socio
                    (id, socio_comercial_id, estado, abierto_por, clave_idempotencia, creado_en, actualizado_en)
                VALUES (?::uuid, ?::uuid, 'BORRADOR', ?::uuid, ?, ?::timestamptz, ?::timestamptz)
                """,
                n.expedienteId(),
                n.socioId(),
                n.abiertoPor(),
                n.clave(),
                ahora,
                ahora);
    }

    public Optional<Ficha> porClave(DSLContext dsl, String clave) {
        return Optional.ofNullable(dsl.fetchOne(FICHA + " WHERE e.clave_idempotencia = ?", clave))
                .map(ExpedienteKybRepositorio::ficha);
    }

    public Optional<Ficha> ficha(DSLContext dsl, UUID socioId) {
        return Optional.ofNullable(dsl.fetchOne(FICHA + " WHERE s.id = ?::uuid", socioId))
                .map(ExpedienteKybRepositorio::ficha);
    }

    /** Bloquea la fila del expediente para decidir sobre ella sin carrera (cribado, representante, resolucion). */
    public Optional<Ficha> fichaParaDecidir(DSLContext dsl, UUID socioId) {
        return Optional.ofNullable(dsl.fetchOne(FICHA + " WHERE s.id = ?::uuid FOR UPDATE OF e", socioId))
                .map(ExpedienteKybRepositorio::ficha);
    }

    public List<Resumen> listar(DSLContext dsl, String estado, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        List<Object> p = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                """
                SELECT s.id AS socio_id, s.razon_social, e.estado, e.creado_en, e.id AS expediente_id
                  FROM publicidad.expediente_kyb_socio e
                  JOIN publicidad.socio_comercial s ON s.id = e.socio_comercial_id
                 WHERE TRUE""");
        if (estado != null) {
            sql.append(" AND e.estado = ?");
            p.add(estado);
        }
        if (antesDe != null) {
            sql.append(" AND (e.creado_en, e.id) < (?::timestamptz, ?::uuid)");
            p.add(antesDe);
            p.add(antesDeId);
        }
        sql.append(" ORDER BY e.creado_en DESC, e.id DESC LIMIT ?");
        p.add(limite);
        return dsl.fetch(sql.toString(), p.toArray())
                .map(f -> new Resumen(
                        f.get("socio_id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("estado", String.class),
                        f.get("creado_en", OffsetDateTime.class),
                        f.get("expediente_id", UUID.class)));
    }

    public List<Documento> documentos(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        """
                        SELECT id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, creado_en
                          FROM publicidad.documento_socio_comercial
                         WHERE socio_comercial_id = ?::uuid ORDER BY creado_en, id
                        """,
                        socioId)
                .map(ExpedienteKybRepositorio::documento);
    }

    /**
     * Designa al representante. Si CAMBIA, el cribado anterior cubria a otra persona: se invalida en el mismo UPDATE
     * ({@code cribado_id} y {@code resultado_cribado} a NULL) y el expediente vuelve a EN_REVISION, salvo que el operador
     * lo haya OBSERVADO con su motivo (R0-641 #1). Re-designar a la misma persona no toca el cribado.
     */
    public void designarRepresentante(DSLContext dsl, UUID socioId, UUID usuarioId, boolean kyc, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio e
                   SET kyc_representante_aprobado = ?,
                       cribado_id = CASE WHEN s.representante_legal_id IS DISTINCT FROM ?::uuid THEN NULL
                                         ELSE e.cribado_id END,
                       resultado_cribado = CASE WHEN s.representante_legal_id IS DISTINCT FROM ?::uuid THEN NULL
                                                ELSE e.resultado_cribado END,
                       estado = CASE WHEN s.representante_legal_id IS NOT DISTINCT FROM ?::uuid THEN e.estado
                                     WHEN e.cribado_id IS NULL THEN e.estado
                                     WHEN e.estado = 'OBSERVADO' AND e.motivo_decision IS NOT NULL THEN e.estado
                                     ELSE 'EN_REVISION' END,
                       actualizado_en = ?::timestamptz, version = COALESCE(e.version, 0) + 1
                  FROM publicidad.socio_comercial s
                 WHERE s.id = e.socio_comercial_id AND e.socio_comercial_id = ?::uuid
                   AND e.estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                kyc,
                usuarioId,
                usuarioId,
                usuarioId,
                ahora,
                socioId);
        dsl.execute(
                "UPDATE publicidad.socio_comercial SET representante_legal_id = ?::uuid WHERE id = ?::uuid",
                usuarioId,
                socioId);
    }

    /**
     * Guarda el cribado y mueve el estado: limpio → EN_REVISION, con coincidencia → OBSERVADO. Una observacion del
     * OPERADOR ({@code motivo_decision} no nulo) no la levanta un cribado: sigue OBSERVADO (R0-641 #4). El cribado solo se
     * guarda si el representante del socio SIGUE siendo el que se cribo (la condicion va en el UPDATE, R1-641 #1); si
     * cambio mientras cumplimiento respondia, devuelve 0 y el cribado de la otra persona no entra. El {@code FOR SHARE} de la
     * subconsulta es lo que hace valer la condicion con {@code designarRepresentante} EN VUELO: sin el bloqueo de fila, el
     * EXISTS se evalua con la instantanea vieja (aun ve a A) y el UPDATE pisaria el NULL que dejo la designacion (R2-641 #1).
     */
    public int guardarCribado(
            DSLContext dsl,
            UUID socioId,
            UUID representanteCribadoId,
            UUID cribadoId,
            String resultado,
            OffsetDateTime ahora) {
        String estado =
                "SIN_COINCIDENCIA".equals(resultado) || "DESCARTADA".equals(resultado) ? "EN_REVISION" : "OBSERVADO";
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET cribado_id = ?::uuid, resultado_cribado = ?,
                       estado = CASE WHEN estado = 'OBSERVADO' AND motivo_decision IS NOT NULL THEN estado ELSE ? END,
                       actualizado_en = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                   AND EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                                WHERE s.id = expediente_kyb_socio.socio_comercial_id
                                  AND s.representante_legal_id = ?::uuid FOR SHARE)
                """,
                cribadoId,
                resultado,
                estado,
                ahora,
                socioId,
                representanteCribadoId);
    }

    /** El evento de cumplimiento: actualiza el expediente de ESE cribado si todavia no esta resuelto. */
    public int alResolverseCribado(DSLContext dsl, UUID cribadoId, String resultado, OffsetDateTime ahora) {
        String estado =
                "DESCARTADA".equals(resultado) || "SIN_COINCIDENCIA".equals(resultado) ? "EN_REVISION" : "OBSERVADO";
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET resultado_cribado = ?,
                       estado = CASE WHEN estado = 'OBSERVADO' AND motivo_decision IS NOT NULL THEN estado ELSE ? END,
                       actualizado_en = ?::timestamptz
                 WHERE cribado_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                resultado,
                estado,
                ahora,
                cribadoId);
    }

    /**
     * La decision, con la precondicion en la escritura: no resuelto, otra persona que la que abrio, y quien decide no es
     * el representante legal del socio ni tiene un vinculo ACTIVO con el (cuatro ojos completo, R0-641 #5).
     */
    public int resolver(DSLContext dsl, UUID socioId, String estado, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET estado = ?, motivo_decision = ?, resuelto_por = ?::uuid, resuelto_en = ?::timestamptz,
                       actualizado_en = ?::timestamptz, version = COALESCE(version, 0) + 1
                 WHERE socio_comercial_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                   AND abierto_por <> ?::uuid
                   AND NOT EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                                    WHERE s.id = expediente_kyb_socio.socio_comercial_id
                                      AND s.representante_legal_id = ?::uuid FOR SHARE)
                   AND NOT EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial r
                                    WHERE r.socio_comercial_id = expediente_kyb_socio.socio_comercial_id
                                      AND r.usuario_id = ?::uuid AND r.estado = 'ACTIVO')
                """,
                estado,
                motivo,
                quien,
                ahora,
                ahora,
                socioId,
                quien,
                quien,
                quien);
    }

    /** Activa al socio POSTULADO (el trigger de R-PUB-12 exige el expediente APROBADO en la misma transaccion). */
    public int activar(DSLContext dsl, UUID socioId, UUID quien) {
        return dsl.execute(
                """
                UPDATE publicidad.socio_comercial SET estado = 'ACTIVO', verificado_por = ?::uuid
                 WHERE id = ?::uuid AND estado = 'POSTULADO'
                """,
                quien,
                socioId);
    }

    /** El anunciante del socio, para que sus piezas de producto tengan dueno (id derivado: una sola fila). */
    public void asegurarAnunciante(DSLContext dsl, UUID socioId, String razonSocial, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en)
                SELECT ?::uuid, 'SOCIO_COMERCIAL', ?::uuid, ?, 'ACTIVO', ?::timestamptz
                 WHERE NOT EXISTS (SELECT 1 FROM publicidad.anunciante WHERE socio_comercial_id = ?::uuid)
                ON CONFLICT (id) DO NOTHING
                """,
                UUID.nameUUIDFromBytes(
                        ("anunciante-del-socio:" + socioId).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                socioId,
                razonSocial,
                ahora,
                socioId);
    }

    private static Ficha ficha(Record f) {
        return new Ficha(
                f.get("socio_id", UUID.class),
                f.get("razon_social", String.class),
                f.get("numero_documento", String.class),
                f.get("matricula_seprec", String.class),
                f.get("domicilio_legal", String.class),
                f.get("estado_socio", String.class),
                f.get("representante_legal_id", UUID.class),
                f.get("expediente_id", UUID.class),
                f.get("estado", String.class),
                f.get("cribado_id", UUID.class),
                f.get("resultado_cribado", String.class),
                Boolean.TRUE.equals(f.get("kyc_representante_aprobado", Boolean.class)),
                f.get("motivo_decision", String.class),
                f.get("abierto_por", UUID.class),
                f.get("resuelto_en", OffsetDateTime.class),
                f.get("creado_en", OffsetDateTime.class),
                f.get("version", Integer.class),
                f.get("rubro", String.class),
                f.get("email_contacto", String.class),
                f.get("telefono_contacto", String.class));
    }

    private static Documento documento(Record f) {
        return new Documento(
                f.get("id", UUID.class),
                f.get("tipo", String.class),
                f.get("clave_objeto", String.class),
                f.get("tipo_contenido", String.class),
                f.get("tamano_bytes", Integer.class),
                f.get("huella_sha256", String.class).trim(),
                f.get("estado", String.class),
                f.get("creado_en", OffsetDateTime.class));
    }
}
