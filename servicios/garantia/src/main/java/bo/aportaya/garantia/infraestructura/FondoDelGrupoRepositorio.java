package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El alta del fondo de un grupo: uno solo por grupo, lo sostiene el indice {@code uq_fondo_garantia_grupo_id}. */
@Component
public class FondoDelGrupoRepositorio {

    public boolean crearSiFalta(DSLContext dsl, UUID grupoId, Moneda moneda, UUID cuentaContableId) {
        return dsl.execute(
                        """
                        INSERT INTO garantia.fondo_garantia (ambito, grupo_id, cuenta_contable_id, moneda, estado)
                        VALUES ('POR_GRUPO', ?::uuid, ?::uuid, ?, 'ACTIVO')
                        ON CONFLICT (grupo_id) DO NOTHING
                        """,
                        grupoId,
                        cuentaContableId,
                        moneda.name())
                == 1;
    }
}
