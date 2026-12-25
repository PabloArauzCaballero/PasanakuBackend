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
     * Las participaciones de los companeros de quien pregunta, y las suyas si {@code conmigo}. Con SU politica de fila ({@code pol_participante_companero}), sin
     * elevar: es ella la que decide a quien se puede encontrar.
     */
    public UUID[] participacionesQueVe(DSLContext dsl, UUID yo, boolean conmigo) {
        return dsl.fetch(
                        "SELECT p.id FROM grupos.participante p WHERE p.estado = 'ACTIVO' AND (? OR p.usuario_id <> ?)",
                        conmigo,
                        yo)
                .getValues(0, UUID.class)
                .toArray(UUID[]::new);
    }

    /**
     * De esas participaciones, las que se ven con ese nombre, o la pedida: hasta dos personas distintas. El nombre con que
     * alguien pidio entrar solo lo lee el sistema; es el que la lista del grupo ya le muestra a quien pregunta.
     */
    public List<Companero> companeros(
            DSLContext dsl, UUID[] queVe, Optional<String> nombre, Optional<UUID> participante) {
        return dsl.fetch(
                        """
                SELECT DISTINCT ON (p.usuario_id) p.usuario_id,
                """
                                + NombreVisible.DE_P
                                + """
                        AS nombre, g.nombre AS grupo
                  FROM grupos.participante p
                  LEFT JOIN grupos.grupo g ON g.id = p.grupo_id
                 WHERE p.id = ANY (?::uuid[])
                   AND (p.id = ?::uuid OR
                """
                                + NombreVisible.comparable(NombreVisible.DE_P)
                                + " = "
                                + NombreVisible.comparable("?::text")
                                + """
                )
                 ORDER BY p.usuario_id, g.nombre, p.id
                 LIMIT 2
                """,
                        queVe,
                        participante.orElse(null),
                        nombre.orElse(null))
                .map(f -> new Companero(
                        f.get("usuario_id", UUID.class), f.get("nombre", String.class), f.get("grupo", String.class)));
    }
}
