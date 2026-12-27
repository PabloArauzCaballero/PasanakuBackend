package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code documento_socio_comercial} (CU-143 paso 2). R-PUB-13: uno VIGENTE por tipo y socio (salvo OTRO); el nuevo pasa
 * el anterior a REEMPLAZADO en la MISMA transaccion y el indice parcial {@code uq_documento_socio_comercial_vigente} lo
 * vuelve a exigir. La clave de idempotencia es UNIQUE en la base (regla 91.2.4). Toda lectura del contenido deja rastro
 * en {@code comun.registro_acceso_datos} (regla 90.2.7): quien, cuando, desde donde; nunca el contenido.
 */
@Component
public class DocumentosDelSocioRepositorio {

    public record Guardado(UUID socioId, Documento documento, UUID subidoPor) {}

    public Optional<Guardado> porClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256,
                               estado, creado_en, subido_por
                          FROM publicidad.documento_socio_comercial
                         WHERE clave_idempotencia = ?
                        """,
                        clave)
                .map(DocumentosDelSocioRepositorio::guardado);
    }

    public Optional<Guardado> deSocio(DSLContext dsl, UUID socioId, UUID documentoId) {
        return dsl.fetchOptional(
                        """
                        SELECT id, socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256,
                               estado, creado_en, subido_por
                          FROM publicidad.documento_socio_comercial
                         WHERE id = ?::uuid AND socio_comercial_id = ?::uuid
                        """,
                        documentoId,
                        socioId)
                .map(DocumentosDelSocioRepositorio::guardado);
    }

    /** Pasa a REEMPLAZADO el VIGENTE de ese tipo (OTRO admite varios: no reemplaza). Devuelve cuantos cambio. */
    public int reemplazarVigente(DSLContext dsl, UUID socioId, String tipo) {
        return dsl.execute(
                """
                UPDATE publicidad.documento_socio_comercial SET estado = 'REEMPLAZADO'
                 WHERE socio_comercial_id = ?::uuid AND tipo = ? AND estado = 'VIGENTE' AND tipo <> 'OTRO'
                """,
                socioId,
                tipo);
    }

    public void insertar(
            DSLContext dsl,
            UUID id,
            UUID socioId,
            String tipo,
            String claveObjeto,
            String tipoContenido,
            int tamano,
            String huella,
            UUID subidoPor,
            String clave,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.documento_socio_comercial
                    (id, socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado,
                     subido_por, clave_idempotencia, creado_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?, 'VIGENTE', ?::uuid, ?, ?::timestamptz)
                """,
                id,
                socioId,
                tipo,
                claveObjeto,
                tipoContenido,
                tamano,
                huella,
                subidoPor,
                clave,
                ahora);
    }

    /** Rastro de la lectura de un documento del expediente: el afectado es el representante (o quien lo subio). */
    public void registrarLectura(
            DSLContext dsl,
            UUID consultor,
            UUID afectado,
            String ip,
            UUID documentoId,
            String motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "registro_acceso_datos")))
                .set(DSL.field(DSL.name("usuario_consultor_id"), UUID.class), consultor)
                .set(DSL.field(DSL.name("usuario_afectado_id"), UUID.class), afectado)
                .set(DSL.field(DSL.name("tipo_dato"), String.class), "DOCUMENTO_IDENTIDAD")
                .set(DSL.field(DSL.name("operacion"), String.class), "LECTURA")
                .set(
                        DSL.field(DSL.name("justificacion"), String.class),
                        "CU-143 documento " + documentoId + ": "
                                + (motivo == null ? "revision del expediente KYB" : motivo))
                .set(DSL.field(DSL.name("cantidad_registros"), Integer.class), 1)
                .set(
                        DSL.field(DSL.name("ip_origen"), String.class),
                        DSL.field("cast({0} as inet)", String.class, DSL.val(ip)))
                .set(DSL.field(DSL.name("fecha_hora"), OffsetDateTime.class), ahora)
                .execute();
    }

    private static Guardado guardado(Record f) {
        return new Guardado(
                f.get("socio_comercial_id", UUID.class),
                new Documento(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("clave_objeto", String.class),
                        f.get("tipo_contenido", String.class),
                        f.get("tamano_bytes", Integer.class),
                        f.get("huella_sha256", String.class).trim(),
                        f.get("estado", String.class),
                        f.get("creado_en", OffsetDateTime.class)),
                f.get("subido_por", UUID.class));
    }
}
