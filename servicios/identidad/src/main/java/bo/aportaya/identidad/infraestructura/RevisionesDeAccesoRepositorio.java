package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RevisionDeAcceso;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code identidad.revision_de_acceso}: solo se agrega. */
@Component
public class RevisionesDeAccesoRepositorio {

    private static final String CAMPOS =
            """
            SELECT r.id, r.revisada_por, u.nombres || ' ' || u.apellidos AS nombre, r.revisada_en, r.asignaciones_vivas,
                   r.asignaciones_sin_uso, r.dias_sin_uso, r.observacion
              FROM identidad.revision_de_acceso r
              LEFT JOIN identidad.usuario u ON u.id = r.revisada_por
            """;

    /** La unicidad de la clave la decide la base, no una consulta previa. */
    public boolean registrar(DSLContext dsl, RevisionDeAcceso r, String clave) {
        return dsl.execute(
                        """
                        INSERT INTO identidad.revision_de_acceso (id, revisada_por, revisada_en, asignaciones_vivas,
                               asignaciones_sin_uso, dias_sin_uso, observacion, clave_idempotencia)
                        VALUES (?, ?, ?::timestamptz, ?, ?, ?, ?, ?)
                        ON CONFLICT (clave_idempotencia) DO NOTHING
                        """,
                        r.id(),
                        r.revisadaPor(),
                        r.revisadaEn(),
                        r.asignacionesVivas(),
                        r.asignacionesSinUso(),
                        r.diasSinUso(),
                        r.observacion().orElse(null),
                        clave)
                == 1;
    }

    /** La escrita con esa clave por esa persona: con la clave de otra no se lee su constancia. */
    public Optional<RevisionDeAcceso> porClave(DSLContext dsl, String clave, UUID quien) {
        return dsl.fetchOptional(CAMPOS + " WHERE r.clave_idempotencia = ? AND r.revisada_por = ?", clave, quien)
                .map(RevisionesDeAccesoRepositorio::aRevision);
    }

    public List<RevisionDeAcceso> ultimas(DSLContext dsl, int cuantas) {
        return dsl.fetch(CAMPOS + " ORDER BY r.revisada_en DESC, r.id DESC LIMIT ?", cuantas)
                .map(RevisionesDeAccesoRepositorio::aRevision);
    }

    private static RevisionDeAcceso aRevision(Record f) {
        return new RevisionDeAcceso(
                f.get("id", UUID.class),
                f.get("revisada_por", UUID.class),
                Optional.ofNullable(f.get("nombre", String.class)),
                f.get("revisada_en", OffsetDateTime.class),
                f.get("asignaciones_vivas", Integer.class),
                f.get("asignaciones_sin_uso", Integer.class),
                f.get("dias_sin_uso", Integer.class),
                Optional.ofNullable(f.get("observacion", String.class)));
    }
}
