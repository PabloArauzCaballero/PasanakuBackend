package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.RESPUESTA_GUARDADA;

import bo.aportaya.conversaciones.generado.tables.records.RespuestaGuardadaRecord;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Los textos que reutiliza el equipo (R-TKT-07). */
@Repository
public class RespuestaGuardadaRepositorio {

    /** Se cambian pocas veces: de a una, para que el titulo, el tope y la version se comprueben sin carreras. */
    public void serializar(DSLContext dsl) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "soporte-respuestas");
    }

    public RespuestaGuardadaRecord nueva(DSLContext dsl) {
        return dsl.newRecord(RESPUESTA_GUARDADA);
    }

    public Optional<RespuestaGuardadaRecord> porId(DSLContext dsl, UUID id) {
        return dsl.selectFrom(RESPUESTA_GUARDADA)
                .where(RESPUESTA_GUARDADA.ID.eq(id))
                .fetchOptional();
    }

    public List<RespuestaGuardadaRecord> activas(DSLContext dsl) {
        return dsl.selectFrom(RESPUESTA_GUARDADA)
                .where(RESPUESTA_GUARDADA.ACTIVA.isTrue())
                .orderBy(DSL.lower(RESPUESTA_GUARDADA.TITULO), RESPUESTA_GUARDADA.ID)
                .fetch();
    }

    public int cuantasActivas(DSLContext dsl) {
        return dsl.fetchCount(RESPUESTA_GUARDADA, RESPUESTA_GUARDADA.ACTIVA.isTrue());
    }

    public boolean tituloEnUso(DSLContext dsl, String titulo, UUID menosEsta) {
        return dsl.fetchExists(
                RESPUESTA_GUARDADA,
                RESPUESTA_GUARDADA
                        .ACTIVA
                        .isTrue()
                        .and(DSL.lower(RESPUESTA_GUARDADA.TITULO).eq(DSL.lower(titulo)))
                        .and(RESPUESTA_GUARDADA.ID.ne(menosEsta)));
    }
}
