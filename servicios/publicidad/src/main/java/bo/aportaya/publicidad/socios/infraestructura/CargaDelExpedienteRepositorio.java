package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal.Criterio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.DatosDelNegocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que se carga en un expediente KYB (E7, CU-143): los datos del negocio, sus beneficiarios finales y quien hizo cada
 * cosa ({@code actuacion_expediente_kyb}, append-only). Cada edicion lleva la version en el {@code WHERE}.
 */
@Component
public class CargaDelExpedienteRepositorio {

    public void anotar(DSLContext dsl, UUID socioId, UUID quien, Actuacion tipo, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.actuacion_expediente_kyb (socio_comercial_id, realizada_por, tipo, realizada_en)
                VALUES (?::uuid, ?::uuid, ?, ?::timestamptz)
                """,
                socioId,
                quien,
                tipo.name(),
                ahora);
    }

    /** Si esa persona cargo algo del expediente: entonces no lo aprueba (R-PUB-30). */
    public boolean cargo(DSLContext dsl, UUID socioId, UUID quien) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.actuacion_expediente_kyb")
                .where(
                        "socio_comercial_id = ?::uuid AND realizada_por = ?::uuid"
                                + " AND tipo IN ('DATOS', 'DOCUMENTO', 'REPRESENTANTE', 'BENEFICIARIOS')",
                        socioId,
                        quien));
    }

    /** Sube la version si es la leida y el expediente sigue abierto; 0 si no. Es el candado de toda edicion. */
    public int tomarVersion(DSLContext dsl, UUID socioId, int version, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET version = COALESCE(version, 0) + 1, actualizado_en = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid AND COALESCE(version, 0) = ? AND estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                ahora,
                socioId,
                version);
    }

    /** Sube la version de un expediente ya bloqueado: cambio algo de lo que alguien puede estar mirando para decidir. */
    public void subirVersion(DSLContext dsl, UUID socioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET version = COALESCE(version, 0) + 1, actualizado_en = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid
                """,
                ahora,
                socioId);
    }

    public void editar(DSLContext dsl, UUID socioId, DatosDelNegocio d) {
        dsl.execute(
                """
                UPDATE publicidad.socio_comercial
                   SET razon_social = ?, numero_documento = ?, matricula_seprec = ?, domicilio_legal = ?, rubro = ?,
                       email_contacto = ?, telefono_contacto = ?
                 WHERE id = ?::uuid
                """,
                d.razonSocial(),
                d.nit(),
                d.matriculaSeprec(),
                d.domicilioLegal(),
                d.rubro(),
                d.emailContacto(),
                d.telefonoContacto(),
                socioId);
    }

    /** El cribado era de otra empresa (cambio la razon social o el NIT): deja de respaldar nada, el de las personas tambien. */
    public void invalidarCribados(DSLContext dsl, UUID socioId) {
        dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio SET cribado_id = NULL, resultado_cribado = NULL,
                       listas_simuladas = NULL
                 WHERE socio_comercial_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                socioId);
        dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio SET cribado_id = NULL, resultado_cribado = NULL,
                       listas_simuladas = NULL
                 WHERE socio_comercial_id = ?::uuid AND sustituido_en IS NULL
                """,
                socioId);
    }

    /** EN_REVISION con la observacion levantada: quien decide vuelve a mirar todo. */
    public int enviarARevision(DSLContext dsl, UUID socioId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.expediente_kyb_socio
                   SET estado = 'EN_REVISION', motivo_decision = NULL, resuelto_por = NULL, resuelto_en = NULL,
                       actualizado_en = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid AND estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                ahora,
                socioId);
    }

    // ------------------------------------------------------------------ beneficiarios finales

    public List<BeneficiarioFinal> beneficiarios(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        """
                        SELECT id, nombre, documento, criterio, porcentaje, expuesto_politicamente, resultado_cribado
                          FROM publicidad.beneficiario_final_socio
                         WHERE socio_comercial_id = ?::uuid AND sustituido_en IS NULL
                         ORDER BY porcentaje DESC NULLS LAST, nombre, id
                        """,
                        socioId)
                .map(f -> new BeneficiarioFinal(
                        f.get("id", UUID.class),
                        f.get("nombre", String.class),
                        f.get("documento", String.class),
                        Criterio.valueOf(f.get("criterio", String.class)),
                        f.get("porcentaje", BigDecimal.class),
                        f.get("expuesto_politicamente", Boolean.class),
                        f.get("resultado_cribado", String.class)));
    }

    public void sustituir(DSLContext dsl, UUID socioId, UUID beneficiarioId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio SET sustituido_en = ?::timestamptz
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND sustituido_en IS NULL
                """,
                ahora,
                beneficiarioId,
                socioId);
    }

    public void declarar(DSLContext dsl, UUID socioId, BeneficiarioFinal b, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.beneficiario_final_socio
                    (id, socio_comercial_id, nombre, documento, criterio, porcentaje, expuesto_politicamente, declarado_por,
                     declarado_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?::numeric, ?, ?::uuid, ?::timestamptz)
                """,
                b.id(),
                socioId,
                b.nombre(),
                b.documento(),
                b.criterio().name(),
                b.porcentaje(),
                b.expuestoPoliticamente(),
                quien,
                ahora);
    }

    /** Solo si esa declaracion sigue vigente: si la sustituyeron mientras se cribaba, el resultado no entra. */
    public void guardarCribado(
            DSLContext dsl, UUID beneficiarioId, UUID cribadoId, String resultado, boolean listasSimuladas) {
        dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio SET cribado_id = ?::uuid, resultado_cribado = ?,
                       listas_simuladas = ?
                 WHERE id = ?::uuid AND sustituido_en IS NULL
                """,
                cribadoId,
                resultado,
                listasSimuladas,
                beneficiarioId);
    }

    /** El oficial resolvio una coincidencia: vale tambien para un beneficiario de un expediente sin resolver. */
    public int alResolverseCribado(DSLContext dsl, UUID cribadoId, String resultado) {
        return dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio b SET resultado_cribado = ?
                  FROM publicidad.expediente_kyb_socio e
                 WHERE b.cribado_id = ?::uuid AND b.sustituido_en IS NULL AND e.socio_comercial_id = b.socio_comercial_id
                   AND e.estado NOT IN ('APROBADO', 'RECHAZADO')
                """,
                resultado,
                cribadoId);
    }

    /**
     * Si algun resultado del expediente, el de la empresa o el de un beneficiario, salio de listas inventadas (TEST). Uno
     * sin marca es de antes de que existiera, cuando no habia otra fuente: cuenta como simulado.
     */
    public boolean conListasSimuladas(DSLContext dsl, UUID socioId) {
        return Boolean.TRUE.equals(dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio
                                        WHERE socio_comercial_id = ?::uuid AND resultado_cribado IS NOT NULL
                                          AND listas_simuladas IS NOT FALSE)
                            OR EXISTS (SELECT 1 FROM publicidad.beneficiario_final_socio
                                        WHERE socio_comercial_id = ?::uuid AND sustituido_en IS NULL
                                          AND resultado_cribado IS NOT NULL AND listas_simuladas IS NOT FALSE) AS hay
                        """,
                        socioId,
                        socioId)
                .get("hay", Boolean.class));
    }
}
