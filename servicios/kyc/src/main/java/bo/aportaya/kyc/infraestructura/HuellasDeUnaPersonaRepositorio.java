package bo.aportaya.kyc.infraestructura;

import bo.aportaya.plataforma.dominio.HuellasDeDocumento.Huella;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Las huellas de los documentos de una persona (condicion 190), una por documento y en cualquier estado. */
@Repository
public class HuellasDeUnaPersonaRepositorio {

    /** Vacio en la posicion de un documento guardado sin huella. */
    public List<Optional<Huella>> de(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT huella_numero, huella_completa, huella_clave FROM kyc.documento_identidad
                         WHERE usuario_id = ?::uuid ORDER BY id
                        """,
                        usuarioId)
                .map(f -> {
                    String numero = f.get("huella_numero", String.class);
                    String clave = f.get("huella_clave", String.class);
                    return numero == null || clave == null
                            ? Optional.<Huella>empty()
                            : Optional.of(new Huella(numero, f.get("huella_completa", String.class), clave));
                });
    }
}
