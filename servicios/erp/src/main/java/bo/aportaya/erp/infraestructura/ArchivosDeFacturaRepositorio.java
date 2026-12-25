package bo.aportaya.erp.infraestructura;

import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code archivo_de_factura}: donde quedo cada archivo, con su huella. Solo se agrega (R-CTB-58). */
@Component
public class ArchivosDeFacturaRepositorio {

    /** Numero de la factura, si esta anulada y si ya no le entran archivos; vacio si no existe. */
    public Optional<Factura> factura(DSLContext dsl, UUID facturaId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT f.numero_factura, f.estado = 'ANULADA' OR erp.fn_ctb_anulado('FACTURA', f.id) AS anulada,
                       erp.fn_ctb_sin_lugar_para_archivos(f.id) AS llena
                  FROM erp.factura_proveedor f WHERE f.id = ?
                """,
                        facturaId))
                .map(f -> new Factura(
                        f.get("numero_factura", String.class),
                        f.get("anulada", Boolean.class),
                        f.get("llena", Boolean.class)));
    }

    public List<Archivo> de(DSLContext dsl, UUID facturaId) {
        return dsl.fetch(
                        """
                SELECT id, clave_objeto, hash_sha256, tipo_contenido, tamano_bytes, subido_en FROM erp.archivo_de_factura
                 WHERE factura_proveedor_id = ? ORDER BY subido_en, id
                """,
                        facturaId)
                .map(ArchivosDeFacturaRepositorio::fila);
    }

    /** El mismo contenido en la misma factura es el mismo archivo: no agrega otra fila. */
    public void anotar(DSLContext dsl, UUID facturaId, ArchivoGuardado guardado, UUID subidoPor, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.archivo_de_factura
                    (id, factura_proveedor_id, clave_objeto, hash_sha256, tipo_contenido, tamano_bytes, subido_por, subido_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                ON CONFLICT (factura_proveedor_id, hash_sha256) DO NOTHING
                """,
                UUID.randomUUID(),
                facturaId,
                guardado.clave().toString(),
                guardado.hashSha256(),
                guardado.tipoMime(),
                (int) guardado.bytes(),
                subidoPor,
                ahora);
    }

    private static Archivo fila(Record f) {
        return new Archivo(
                f.get("id", UUID.class),
                f.get("clave_objeto", String.class),
                f.get("hash_sha256", String.class),
                f.get("tipo_contenido", String.class),
                f.get("tamano_bytes", Integer.class),
                f.get("subido_en", OffsetDateTime.class));
    }

    public record Factura(String numero, boolean anulada, boolean llena) {}

    public record Archivo(UUID id, String clave, String hash, String tipo, int bytes, OffsetDateTime subidoEn) {}
}
