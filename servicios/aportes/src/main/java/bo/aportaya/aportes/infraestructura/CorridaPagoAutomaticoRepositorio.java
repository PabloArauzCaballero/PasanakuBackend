package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code corrida_pago_automatico}: la constancia de cada corrida, solo de agregar. Una fila al empezar y otra al cerrar, que apunta a
 * la primera. La lee ALR-62 ({@code fn_ops_pago_automatico}).
 */
@Component
public class CorridaPagoAutomaticoRepositorio {

    /** @return la fila, para cerrarla despues */
    public UUID empezar(DSLContext dsl, LocalDate dia, OffsetDateTime ahora) {
        return registrar(dsl, null, dia, ahora, false, 0, 0, 0, 0);
    }

    public void cerrar(
            DSLContext dsl,
            UUID inicio,
            LocalDate dia,
            OffsetDateTime ahora,
            boolean terminada,
            int pedidas,
            int noCorresponde,
            int sinDatos,
            int fallidas) {
        registrar(dsl, inicio, dia, ahora, terminada, pedidas, noCorresponde, sinDatos, fallidas);
    }

    private static UUID registrar(
            DSLContext dsl,
            UUID inicio,
            LocalDate dia,
            OffsetDateTime ahora,
            boolean terminada,
            int pedidas,
            int noCorresponde,
            int sinDatos,
            int fallidas) {
        var id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO aportes.corrida_pago_automatico
                    (id, inicio_id, dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas)
                VALUES (?, ?, ?, ?::timestamptz, ?, ?, ?, ?, ?)
                """,
                id,
                inicio,
                dia,
                ahora,
                terminada,
                pedidas,
                noCorresponde,
                sinDatos,
                fallidas);
        return id;
    }
}
