package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.Companero;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-12 (condicion 159) · a que companero se le quiere transferir. */
@Component
public class CompaneroRepositorio {

    /**
     * Los companeros con ese alias, o el de esa participacion: hasta dos personas distintas, con el nombre y el grupo que quien
     * pregunta ya ve. Con la politica de fila de la sesion ({@code pol_participante_companero}), sin elevar.
     */
    public List<Companero> companeros(DSLContext dsl, UUID yo, Optional<String> alias, Optional<UUID> participante) {
        return dsl.fetch(
                        """
                SELECT DISTINCT ON (p.usuario_id) p.usuario_id, p.alias, g.nombre AS grupo
                  FROM grupos.participante p
                  LEFT JOIN grupos.grupo g ON g.id = p.grupo_id
                 WHERE p.estado = 'ACTIVO' AND p.usuario_id <> ?
                   AND (p.alias = ?::text OR p.id = ?::uuid)
                 ORDER BY p.usuario_id, g.nombre, p.id
                 LIMIT 2
                """,
                        yo,
                        alias.orElse(null),
                        participante.orElse(null))
                .map(f -> new Companero(
                        f.get("usuario_id", UUID.class), f.get("alias", String.class), f.get("grupo", String.class)));
    }
}
