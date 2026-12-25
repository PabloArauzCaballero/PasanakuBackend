package bo.aportaya.notificaciones.infraestructura;

import static bo.aportaya.notificaciones.generado.Tables.SENAL_DE_VIDA;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Persistencia de {@code notificaciones.senal_de_vida}: una fila por emisor, que solo avanza. */
@Component
public class SenalDeVidaRepositorio {

    /** Bloquea la fila hasta el commit: la señal que vuelve y el vigía que mira no se cruzan. */
    public Optional<OffsetDateTime> ultima(DSLContext dsl, String emisor) {
        return dsl.select(SENAL_DE_VIDA.ULTIMA_EN)
                .from(SENAL_DE_VIDA)
                .where(SENAL_DE_VIDA.EMISOR.eq(emisor))
                .forUpdate()
                .fetchOptional(SENAL_DE_VIDA.ULTIMA_EN);
    }

    /** Deja la señal, o crea la fila si es la primera vez. Una hora más vieja que la guardada no la atrasa. */
    public void guardar(DSLContext dsl, String emisor, OffsetDateTime ahora) {
        dsl.insertInto(SENAL_DE_VIDA)
                .set(SENAL_DE_VIDA.ID, UUID.randomUUID())
                .set(SENAL_DE_VIDA.EMISOR, emisor)
                .set(SENAL_DE_VIDA.ULTIMA_EN, ahora)
                .onConflict(SENAL_DE_VIDA.EMISOR)
                .doUpdate()
                .set(SENAL_DE_VIDA.ULTIMA_EN, ahora)
                .where(SENAL_DE_VIDA.ULTIMA_EN.lt(ahora))
                .execute();
    }
}
