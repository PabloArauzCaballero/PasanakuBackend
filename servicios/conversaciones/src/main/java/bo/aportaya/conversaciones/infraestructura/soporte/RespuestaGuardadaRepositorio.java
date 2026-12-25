package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.RESPUESTA_GUARDADA;
import static bo.aportaya.conversaciones.generado.Tables.VERSION_RESPUESTA_GUARDADA;

import bo.aportaya.conversaciones.generado.tables.records.RespuestaGuardadaRecord;
import bo.aportaya.conversaciones.generado.tables.records.VersionRespuestaGuardadaRecord;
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

    /** Cada cambio deja su fila, en la misma transaccion: quien, cuando y como quedo. */
    public void guardar(DSLContext dsl, RespuestaGuardadaRecord r) {
        r.store();
        dsl.insertInto(VERSION_RESPUESTA_GUARDADA)
                .set(VERSION_RESPUESTA_GUARDADA.ID, UUID.randomUUID())
                .set(VERSION_RESPUESTA_GUARDADA.RESPUESTA_GUARDADA_ID, r.getId())
                .set(VERSION_RESPUESTA_GUARDADA.VERSION, r.getVersion())
                .set(VERSION_RESPUESTA_GUARDADA.TITULO, r.getTitulo())
                .set(VERSION_RESPUESTA_GUARDADA.TEXTO, r.getTexto())
                .set(VERSION_RESPUESTA_GUARDADA.CATEGORIA, r.getCategoria())
                .set(VERSION_RESPUESTA_GUARDADA.ACTIVA, r.getActiva())
                .set(VERSION_RESPUESTA_GUARDADA.AUTOR_ID, r.getActualizadaPor())
                .set(VERSION_RESPUESTA_GUARDADA.OCURRIDO_EN, r.getActualizadaEn())
                .execute();
    }

    public List<VersionRespuestaGuardadaRecord> versiones(DSLContext dsl, UUID id, Long antesDe, int limite) {
        var c = VERSION_RESPUESTA_GUARDADA.RESPUESTA_GUARDADA_ID.eq(id);
        return dsl.selectFrom(VERSION_RESPUESTA_GUARDADA)
                .where(antesDe == null ? c : c.and(VERSION_RESPUESTA_GUARDADA.VERSION.lt(antesDe)))
                .orderBy(VERSION_RESPUESTA_GUARDADA.VERSION.desc())
                .limit(limite)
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
