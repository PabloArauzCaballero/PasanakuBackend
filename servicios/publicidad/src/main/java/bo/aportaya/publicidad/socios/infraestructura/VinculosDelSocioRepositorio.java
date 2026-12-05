package bo.aportaya.publicidad.socios.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El vinculo ACTIVO de un usuario con un socio y su rol (control a nivel de objeto del portal, ADR-065). */
@Component
public class VinculosDelSocioRepositorio {

    /** El rol del vinculo ACTIVO; vacio si no hay vinculo, el socio no existe o el vinculo no tiene rol. */
    public Optional<String> rolActivo(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT r.rol FROM publicidad.representante_socio_comercial r
                         WHERE r.socio_comercial_id = ?::uuid AND r.usuario_id = ?::uuid AND r.estado = 'ACTIVO'
                         ORDER BY r.creado_en LIMIT 1
                        """,
                        socioId,
                        usuarioId))
                .map(f -> f.get(0, String.class));
    }

    public boolean existeSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchExists(
                dsl.selectOne().from("publicidad.socio_comercial").where("id = ?::uuid", socioId));
    }
}
