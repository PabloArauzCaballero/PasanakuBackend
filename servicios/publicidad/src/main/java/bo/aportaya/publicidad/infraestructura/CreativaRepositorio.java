package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.VersionDePieza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code pieza_creativa} y {@code revision_creativa}. */
@Component
public class CreativaRepositorio {

    private static final String ESQUEMA = "publicidad";

    public void subirPieza(
            DSLContext dsl,
            UUID id,
            UUID anuncianteId,
            String titulo,
            String texto,
            String urlRecurso,
            String tipoRecurso,
            OffsetDateTime ahora,
            UUID subidaPor) {

        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "pieza_creativa")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("anunciante_id", UUID.class), anuncianteId)
                .set(DSL.field("titulo", String.class), titulo)
                .set(DSL.field("texto", String.class), texto)
                .set(DSL.field("url_recurso", String.class), urlRecurso)
                .set(DSL.field("tipo_recurso", String.class), tipoRecurso)
                .set(DSL.field("estado_moderacion", String.class), "PENDIENTE")
                .set(DSL.field("creada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("subida_por", UUID.class), subidaPor)
                .execute();
    }

    /**
     * La pieza, con bloqueo.
     *
     * <p>{@code FOR UPDATE} porque «ya fue revisada» se decide leyendo su estado, y no
     * hay unico en {@code revision_creativa} que impida dos revisiones simultaneas. Y porque lo que se aprueba es el
     * contenido leido aca: hasta el commit nadie lo puede editar.
     */
    public Optional<Pieza> bloqueada(DSLContext dsl, UUID id) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("anunciante_id", UUID.class),
                        DSL.field("titulo", String.class),
                        DSL.field("texto", String.class),
                        DSL.field("url_recurso", String.class),
                        DSL.field("tipo_recurso", String.class),
                        DSL.field("estado_moderacion", String.class),
                        DSL.field("subida_por", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "pieza_creativa")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(f -> new Pieza(
                        f.get("id", UUID.class),
                        f.get("anunciante_id", UUID.class),
                        VersionDePieza.de(
                                f.get("titulo", String.class),
                                f.get("texto", String.class),
                                f.get("url_recurso", String.class),
                                f.get("tipo_recurso", String.class)),
                        f.get("estado_moderacion", String.class),
                        f.get("subida_por", UUID.class)));
    }

    public boolean tieneRevision(DSLContext dsl, UUID piezaId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name(ESQUEMA, "revision_creativa")))
                .where(DSL.field("pieza_creativa_id", UUID.class).eq(piezaId)));
    }

    public UUID revisar(
            DSLContext dsl, UUID piezaId, UUID revisadaPor, String decision, String motivo, OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "revision_creativa")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("pieza_creativa_id", UUID.class), piezaId)
                .set(DSL.field("revisada_por", UUID.class), revisadaPor)
                .set(DSL.field("decision", String.class), decision)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("revisada_en", OffsetDateTime.class), ahora)
                .execute();
        dsl.update(DSL.table(DSL.name(ESQUEMA, "pieza_creativa")))
                .set(DSL.field("estado_moderacion", String.class), decision)
                .where(DSL.field("id", UUID.class).eq(piezaId))
                .execute();
        return id;
    }

    /**
     * El usuario duenio del anunciante de la pieza (D8-B: {@code anunciante.usuario_dueno_id}); vacio si el anunciante no
     * tiene duenio asignado o la pieza no existe. Es dato propio de este esquema: no se le pregunta a nadie
     * (regla 98.1.1).
     */
    public Optional<UUID> duenoDeLaPieza(DSLContext dsl, UUID piezaId) {
        return dsl.select(DSL.field("a.usuario_dueno_id", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "pieza_creativa")).as("p"))
                .join(DSL.table(DSL.name(ESQUEMA, "anunciante")).as("a"))
                .on(DSL.field("a.id", UUID.class).eq(DSL.field("p.anunciante_id", UUID.class)))
                .where(DSL.field("p.id", UUID.class).eq(piezaId))
                .fetchOptional(f -> f.get("a.usuario_dueno_id", UUID.class));
    }

    public record Pieza(UUID id, UUID anuncianteId, String version, String estadoModeracion, UUID subidaPor) {}
}
