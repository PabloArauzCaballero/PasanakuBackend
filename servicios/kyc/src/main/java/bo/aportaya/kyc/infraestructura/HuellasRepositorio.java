package bo.aportaya.kyc.infraestructura;

import bo.aportaya.plataforma.dominio.HuellasDeDocumento.Huella;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Las huellas de {@code documento_identidad} (condicion 125). Un documento rechazado no es de nadie y no cuenta. */
@Repository
public class HuellasRepositorio {

    public record DeUnaPersona(UUID usuarioId, Huella huella) {}

    /** Quienes tienen un documento con alguno de esos numeros, calculado con esa clave. */
    public List<DeUnaPersona> conNumero(DSLContext dsl, String claveId, Collection<String> numeros) {
        return dsl.fetch(
                        """
                        SELECT usuario_id, huella_numero, huella_completa FROM kyc.documento_identidad
                         WHERE huella_clave = ? AND huella_numero = ANY(?::varchar[]) AND estado <> 'RECHAZADA'
                         ORDER BY usuario_id, id
                        """,
                        claveId,
                        numeros.toArray(String[]::new))
                .map(f -> new DeUnaPersona(
                        f.get("usuario_id", UUID.class),
                        new Huella(
                                f.get("huella_numero", String.class),
                                f.get("huella_completa", String.class),
                                claveId)));
    }

    /** De esas personas, las que tienen un documento comparable con esa clave. */
    public Set<UUID> comparables(DSLContext dsl, String claveId, Collection<UUID> usuarioIds) {
        return new HashSet<>(dsl.fetch(
                        """
                        SELECT DISTINCT usuario_id FROM kyc.documento_identidad
                         WHERE huella_clave = ? AND huella_numero IS NOT NULL AND estado <> 'RECHAZADA'
                           AND usuario_id = ANY(?::uuid[])
                        """,
                        claveId,
                        usuarioIds.toArray(UUID[]::new))
                .getValues("usuario_id", UUID.class));
    }
}
