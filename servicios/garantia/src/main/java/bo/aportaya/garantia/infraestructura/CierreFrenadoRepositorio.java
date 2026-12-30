package bo.aportaya.garantia.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los cierres frenados se leen de la bandeja de salida: el fondo sigue vivo y ya se habia intentado cerrar. */
@Component
public class CierreFrenadoRepositorio {

    public static final String FRENADO = "garantia.cierre_frenado";

    public boolean yaAnotado(DSLContext dsl, UUID grupoId) {
        return !dsl.fetch("SELECT 1 FROM garantia.evento_dominio WHERE tipo = ? AND agregado_id = ?", FRENADO, grupoId)
                .isEmpty();
    }

    public List<UUID> pendientes(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT f.grupo_id FROM garantia.fondo_garantia f
                         WHERE f.estado <> 'CERRADO' AND f.grupo_id IS NOT NULL
                           AND EXISTS (SELECT 1 FROM garantia.evento_dominio e
                                        WHERE e.tipo = ? AND e.agregado_id = f.grupo_id)
                         ORDER BY f.grupo_id
                        """,
                        FRENADO)
                .map(f -> f.get(0, UUID.class));
    }
}
