package bo.aportaya.aportes.infraestructura;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code corrida_pago_automatico}: la constancia de cada corrida, solo de agregar. La lee ALR-62 ({@code fn_ops_pago_automatico}). */
@Component
public class CorridaPagoAutomaticoRepositorio {

    public void registrar(
            DSLContext dsl,
            LocalDate dia,
            OffsetDateTime ahora,
            boolean terminada,
            int pedidas,
            int noCorresponde,
            int sinDatos,
            int fallidas) {
        dsl.execute(
                """
                INSERT INTO aportes.corrida_pago_automatico
                    (id, dia, corrida_en, terminada, pedidas, no_corresponde, sin_datos, fallidas)
                VALUES (?, ?, ?::timestamptz, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                dia,
                ahora,
                terminada,
                pedidas,
                noCorresponde,
                sinDatos,
                fallidas);
    }
}
