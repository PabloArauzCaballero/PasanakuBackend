package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.Record;

/** De fila a dominio, para {@link ExpedienteKybRepositorio}. */
final class FilasDelExpediente {

    private FilasDelExpediente() {}

    static Ficha ficha(Record f) {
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

    static Documento documento(Record f) {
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
