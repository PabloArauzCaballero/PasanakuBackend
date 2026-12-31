package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.DestinatarioDeReclamo;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** De quien es un reclamo y con que codigo lo ve, a partir del reclamo o de una instancia suya. Nada mas sale de aca. */
@Component
public class DestinatarioDeReclamoRepositorio {

    public Optional<DestinatarioDeReclamo> delReclamo(DSLContext dsl, UUID reclamoId) {
        return leer(
                dsl,
                "SELECT r.usuario_id, r.codigo FROM cumplimiento.reclamo_cliente r WHERE r.id = ?::uuid",
                reclamoId);
    }

    public Optional<DestinatarioDeReclamo> deLaInstancia(DSLContext dsl, UUID instanciaId) {
        return leer(
                dsl,
                """
                SELECT r.usuario_id, r.codigo
                  FROM cumplimiento.instancia_reclamo i
                  JOIN cumplimiento.reclamo_cliente r ON r.id = i.reclamo_id
                 WHERE i.id = ?::uuid
                """,
                instanciaId);
    }

    private static Optional<DestinatarioDeReclamo> leer(DSLContext dsl, String consulta, UUID id) {
        return dsl.fetchOptional(consulta, id.toString())
                .map(f -> new DestinatarioDeReclamo(f.get(0, UUID.class), f.get(1, String.class)));
    }
}
