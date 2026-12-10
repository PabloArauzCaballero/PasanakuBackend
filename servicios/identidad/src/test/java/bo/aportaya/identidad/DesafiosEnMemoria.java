package bo.aportaya.identidad;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Doble DECLARADO de {@link DesafiosDeStepUpRepositorio} para las pruebas unitarias con {@code Datos} simulado (sin base):
 * guarda en un mapa lo que en produccion vive en {@code identidad.desafio_step_up}, con la misma regla de un solo uso por
 * su dueno. La prueba contra PostgreSQL real, con dos instancias, es {@code CU04DesafiosEntreReplicasTest}.
 */
public final class DesafiosEnMemoria extends DesafiosDeStepUpRepositorio {

    private final Map<UUID, Abierto> abiertos = new HashMap<>();

    @Override
    public void abrir(
            DSLContext dsl,
            UUID id,
            UUID usuarioId,
            String proposito,
            String tipoDeFactor,
            Instant ahora,
            Instant expiraEn,
            AtaduraDeEvidencia atadura,
            String huellaDeLigadura) {
        abiertos.put(id, new Abierto(id, usuarioId, proposito, tipoDeFactor, expiraEn, atadura, huellaDeLigadura));
    }

    @Override
    public Optional<Abierto> consumir(DSLContext dsl, UUID id, UUID usuarioId, Instant ahora) {
        Abierto a = abiertos.get(id);
        if (a == null || !a.usuarioId().equals(usuarioId) || !ahora.isBefore(a.expiraEn())) {
            return Optional.empty();
        }
        return Optional.ofNullable(abiertos.remove(id));
    }
}
