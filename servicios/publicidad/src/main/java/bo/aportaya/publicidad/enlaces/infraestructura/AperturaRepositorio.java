package bo.aportaya.publicidad.enlaces.infraestructura;

import static bo.aportaya.publicidad.generado.Tables.APERTURA_DIARIA;

import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code apertura_diaria}: un contador por recurso, dia, tipo y robot (R-ENL-08). */
@Component
public class AperturaRepositorio {

    /** Suma una en una sola sentencia: dos a la vez no se pisan ni abren dos filas. */
    public void sumar(DSLContext dsl, Apertura a, LocalDate dia) {
        dsl.insertInto(APERTURA_DIARIA)
                .set(APERTURA_DIARIA.ID, UUID.randomUUID())
                .set(APERTURA_DIARIA.RECURSO_TIPO, a.recursoTipo())
                .set(APERTURA_DIARIA.RECURSO_ID, a.recursoId())
                .set(APERTURA_DIARIA.DIA, dia)
                .set(APERTURA_DIARIA.TIPO, a.tipo())
                .set(APERTURA_DIARIA.ROBOT, a.robot())
                .set(APERTURA_DIARIA.TOTAL, 1L)
                .onConflict(
                        APERTURA_DIARIA.RECURSO_TIPO,
                        APERTURA_DIARIA.RECURSO_ID,
                        APERTURA_DIARIA.DIA,
                        APERTURA_DIARIA.TIPO,
                        APERTURA_DIARIA.ROBOT)
                .doUpdate()
                .set(APERTURA_DIARIA.TOTAL, APERTURA_DIARIA.TOTAL.plus(1))
                .execute();
    }

    public List<Fila> entre(DSLContext dsl, String recursoTipo, UUID recursoId, LocalDate desde, LocalDate hasta) {
        return dsl.select(APERTURA_DIARIA.DIA, APERTURA_DIARIA.TIPO, APERTURA_DIARIA.ROBOT, APERTURA_DIARIA.TOTAL)
                .from(APERTURA_DIARIA)
                .where(APERTURA_DIARIA.RECURSO_TIPO.eq(recursoTipo))
                .and(APERTURA_DIARIA.RECURSO_ID.eq(recursoId))
                .and(APERTURA_DIARIA.DIA.between(desde, hasta))
                .fetch(f -> new Fila(f.value1(), f.value2(), f.value3(), f.value4()));
    }

    public record Fila(LocalDate dia, String tipo, boolean robot, long total) {}
}
