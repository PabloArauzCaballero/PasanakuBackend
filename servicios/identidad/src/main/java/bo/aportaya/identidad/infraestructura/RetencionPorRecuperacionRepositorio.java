package bo.aportaya.identidad.infraestructura;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * CU-09 §4b · cuando una recuperacion asistida retiene la salida de plata de la cuenta.
 *
 * <p>Pedir una recuperacion no exige sesion, asi que un pedido nunca retiene por si solo: hace falta que una persona del
 * equipo haya comprobado la identidad. Y hay un tope por CUENTA, sumando todos sus pedidos: quien insiste no lo renueva.
 */
@Repository
public class RetencionPorRecuperacionRepositorio {

    /** Siete dias sumados dentro de noventa. */
    static final Duration TOPE = Duration.ofDays(7);

    static final Duration VENTANA = Duration.ofDays(90);

    /** Hasta cuando se retiene, si se retiene: lo que queda del tope de la cuenta. */
    public Optional<OffsetDateTime> hasta(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        SELECT COALESCE(sum(retenida_segundos + COALESCE(
                                   EXTRACT(EPOCH FROM ?::timestamptz - retenida_desde), 0)), 0)::bigint AS segundos,
                               COALESCE(bool_or(retenida_desde IS NOT NULL
                                   AND estado IN ('VERIFICADA','APROBADA','EMITIDA')), false) AS avanzada
                        FROM identidad.recuperacion_asistida
                        WHERE usuario_id = ? AND (retenida_desde IS NOT NULL OR retenida_hasta > ?::timestamptz)
                        """,
                        ahora,
                        usuarioId,
                        ahora.minus(VENTANA))
                .filter(f -> f.get("avanzada", Boolean.class))
                .map(f -> TOPE.minus(Duration.ofSeconds(f.get("segundos", Long.class))))
                .filter(Duration::isPositive)
                .map(ahora::plus);
    }

    /** Una persona del equipo comprobo la identidad: desde aca corre. */
    public void abrir(DSLContext dsl, UUID pedidoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida SET retenida_desde = ?::timestamptz
                WHERE id = ? AND retenida_desde IS NULL
                """,
                ahora,
                pedidoId);
    }

    /** Los que ya no estan avanzados dejan de retener y suman lo suyo. Se llama despues de cada cambio de estado. */
    public void cerrarTerminadas(DSLContext dsl, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.recuperacion_asistida
                SET retenida_segundos = retenida_segundos
                        + GREATEST(0, EXTRACT(EPOCH FROM ?::timestamptz - retenida_desde))::int,
                    retenida_hasta = ?::timestamptz, retenida_desde = NULL
                WHERE retenida_desde IS NOT NULL AND estado NOT IN ('VERIFICADA','APROBADA','EMITIDA')
                """,
                ahora,
                ahora);
    }
}
