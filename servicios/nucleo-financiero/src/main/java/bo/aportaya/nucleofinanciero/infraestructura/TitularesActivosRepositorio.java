package bo.aportaya.nucleofinanciero.infraestructura;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-34 · las personas que hoy tienen una billetera propia en uso. Solo identificadores (regla 90.1.8). */
@Component
public class TitularesActivosRepositorio {

    /** Activa o limitada: las dos operan y pagan tarifa. Una persona con billetera en varias monedas sale una vez. */
    static final String PAGINA =
            """
            SELECT DISTINCT usuario_id
              FROM nucleo_financiero.cuenta_billetera
             WHERE tipo = 'USUARIO' AND estado IN ('ACTIVA', 'LIMITADA')
               AND usuario_id > ?::uuid
             ORDER BY usuario_id
             LIMIT ?
            """;

    private static final UUID PRIMERA = new UUID(0L, 0L);

    public List<UUID> despuesDe(DSLContext dsl, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(PAGINA, despuesDe.orElse(PRIMERA).toString(), limite).map(f -> f.get(0, UUID.class));
    }
}
