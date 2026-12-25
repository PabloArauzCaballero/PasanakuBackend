package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.PersonaParaCribar;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Repository;

/** Nombre y nacimiento de las personas, para comparar con las listas (condicion 125). Una cuenta de servicio no es una persona. */
@Repository
public class PersonasParaCribadoRepositorio {

    /**
     * Las siguientes a {@code ultimo} que ya pasaron la verificacion de identidad. Quien todavia no la paso no opera, y se la
     * criba cuando la pase.
     */
    public List<PersonaParaCribar> despuesDe(DSLContext dsl, UUID ultimo, int limite) {
        return leer(dsl.fetch(
                """
                        SELECT u.id, u.nombres, u.apellidos, u.fecha_nacimiento FROM identidad.usuario u
                         WHERE (?::uuid IS NULL OR u.id > ?::uuid) AND u.eliminado_en IS NULL
                           AND u.estado NOT IN ('PRE_REGISTRO', 'INCOMPLETO_KYC', 'PENDIENTE_VERIFICACION', 'ELIMINADO')
                           AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio c WHERE c.usuario_id = u.id)
                           AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                                            WHERE a.usuario_id = u.id AND r.codigo LIKE 'SERVICIO\\_%')
                         ORDER BY u.id LIMIT ?
                        """,
                ultimo, ultimo, limite));
    }

    /** Esas, en cualquier estado: a quien se acaba de aprobar se la criba aunque su cuenta todavia no este activa. */
    public List<PersonaParaCribar> de(DSLContext dsl, Collection<UUID> usuarioIds) {
        return leer(dsl.fetch(
                """
                        SELECT u.id, u.nombres, u.apellidos, u.fecha_nacimiento FROM identidad.usuario u
                         WHERE u.id = ANY(?::uuid[]) ORDER BY u.id
                        """,
                (Object) usuarioIds.toArray(UUID[]::new)));
    }

    private static List<PersonaParaCribar> leer(Result<Record> filas) {
        return filas.map(f -> new PersonaParaCribar(
                f.get("id", UUID.class),
                (f.get("nombres", String.class) + " " + f.get("apellidos", String.class)).strip(),
                f.get("fecha_nacimiento", LocalDate.class)));
    }
}
