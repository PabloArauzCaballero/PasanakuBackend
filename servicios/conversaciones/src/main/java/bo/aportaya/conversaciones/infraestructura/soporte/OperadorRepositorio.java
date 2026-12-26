package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.OPERADOR_SOPORTE;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record2;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Quien usa la bandeja. Abrirla con TICKET_ATENDER en el token es la prueba local de ese permiso (ADR-075). */
@Repository
public class OperadorRepositorio {

    /** Cada cuanto se vuelve a anotar la actividad: una bandeja que se refresca no escribe en cada lectura. */
    private static final Duration REFRESCO = Duration.ofMinutes(5);

    private static final int LISTADOS = 100;

    public void presente(DSLContext dsl, UUID operador, OffsetDateTime ahora) {
        dsl.insertInto(OPERADOR_SOPORTE)
                .set(OPERADOR_SOPORTE.ID, UUID.randomUUID())
                .set(OPERADOR_SOPORTE.OPERADOR_ID, operador)
                .set(OPERADOR_SOPORTE.ULTIMA_ACTIVIDAD_EN, ahora)
                .onConflict(OPERADOR_SOPORTE.OPERADOR_ID)
                .doUpdate()
                .set(OPERADOR_SOPORTE.ULTIMA_ACTIVIDAD_EN, ahora)
                .where(OPERADOR_SOPORTE.ULTIMA_ACTIVIDAD_EN.lt(ahora.minus(REFRESCO)))
                .execute();
    }

    public void nombrar(DSLContext dsl, UUID operador, String alias) {
        dsl.update(OPERADOR_SOPORTE)
                .set(OPERADOR_SOPORTE.ALIAS, alias)
                .where(OPERADOR_SOPORTE.OPERADOR_ID.eq(operador))
                .execute();
    }

    public boolean activo(DSLContext dsl, UUID operador, OffsetDateTime desde) {
        return dsl.fetchExists(
                OPERADOR_SOPORTE,
                OPERADOR_SOPORTE.OPERADOR_ID.eq(operador).and(OPERADOR_SOPORTE.ULTIMA_ACTIVIDAD_EN.ge(desde)));
    }

    public List<UUID> activosDesde(DSLContext dsl, OffsetDateTime desde) {
        return dsl.select(OPERADOR_SOPORTE.OPERADOR_ID)
                .from(OPERADOR_SOPORTE)
                .where(OPERADOR_SOPORTE.ULTIMA_ACTIVIDAD_EN.ge(desde))
                .orderBy(DSL.lower(OPERADOR_SOPORTE.ALIAS).asc().nullsLast(), OPERADOR_SOPORTE.OPERADOR_ID)
                .limit(LISTADOS)
                .fetch(OPERADOR_SOPORTE.OPERADOR_ID);
    }

    public Map<UUID, String> alias(DSLContext dsl, Collection<UUID> operadores) {
        return dsl.select(OPERADOR_SOPORTE.OPERADOR_ID, OPERADOR_SOPORTE.ALIAS)
                .from(OPERADOR_SOPORTE)
                .where(OPERADOR_SOPORTE.OPERADOR_ID.in(operadores).and(OPERADOR_SOPORTE.ALIAS.isNotNull()))
                .fetchMap(Record2::value1, Record2::value2);
    }
}
