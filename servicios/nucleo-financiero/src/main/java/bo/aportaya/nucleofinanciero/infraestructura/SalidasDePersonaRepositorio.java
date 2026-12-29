package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * {@code nucleo_financiero.salidas_de_persona}. Se lee con el rol de sistema: la persona no puede ver esa fila, y con su sesion
 * la respuesta seria siempre «puede».
 */
@Repository
public class SalidasDePersonaRepositorio {

    /** Las cuentas de sistema, de un grupo o de un negocio no son de una persona: no se frenan por aca. Va despues de bloquear la cuenta. */
    static boolean habilitadas(DSLContext dsl, UUID usuarioId) {
        return usuarioId == null
                || Datos.comoSistema(dsl, () -> dsl.fetchOne(
                                """
                                SELECT NOT EXISTS (SELECT 1 FROM nucleo_financiero.salidas_de_persona
                                                    WHERE usuario_id = ? AND NOT habilitadas)
                                """,
                                usuarioId)
                        .get(0, Boolean.class));
    }

    /**
     * Si el dinero de la billetera de esa orden puede salir. Bloquea la billetera: un cambio que llega a la vez espera, y el que
     * ya llego se ve.
     */
    public static boolean titularDeLaOrdenPuedeSacar(DSLContext dsl, UUID ordenId) {
        return Datos.comoSistema(dsl, () -> {
            UUID usuarioId = dsl.fetchOne(
                            """
                            SELECT c.usuario_id FROM nucleo_financiero.cuenta_billetera c
                             WHERE c.id = (SELECT o.cuenta_billetera_id FROM nucleo_financiero.orden_retiro o WHERE o.id = ?)
                               FOR UPDATE
                            """,
                            ordenId)
                    .get("usuario_id", UUID.class);
            return habilitadas(dsl, usuarioId);
        });
    }

    public record Salidas(UUID usuarioId, boolean habilitadas, OffsetDateTime decididaEn) {}

    /** Las que siguen sin salidas y las habilitadas desde {@code desde}. Con las filas tomadas: un cambio a la vez espera. */
    public List<Salidas> paraRepetir(DSLContext dsl, Optional<UUID> despuesDe, OffsetDateTime desde, int cuantas) {
        return Datos.comoSistema(dsl, () -> {
            var ids = dsl.fetch(
                            """
                            SELECT usuario_id FROM nucleo_financiero.salidas_de_persona
                             WHERE usuario_id > ?::uuid GROUP BY usuario_id
                            HAVING bool_or(NOT habilitadas) OR max(plazo_decidido_en) >= ?::timestamptz
                             ORDER BY usuario_id LIMIT ?
                            """,
                            despuesDe.orElse(new UUID(0, 0)),
                            desde,
                            cuantas)
                    .getValues(0, UUID.class);
            return ids.stream().map(id -> total(dsl, id).orElseThrow()).toList();
        });
    }

    /** El total de una persona: puede si ningun origen lo impide. Toma sus filas. */
    private static Optional<Salidas> total(DSLContext dsl, UUID usuarioId) {
        var filas = dsl.fetch(
                """
                SELECT habilitadas, plazo_decidido_en FROM nucleo_financiero.salidas_de_persona WHERE usuario_id = ?
                 ORDER BY origen FOR UPDATE
                """,
                usuarioId);
        return filas.stream()
                .map(f -> f.get("plazo_decidido_en", OffsetDateTime.class))
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .map(cuando -> new Salidas(
                        usuarioId, filas.stream().allMatch(f -> f.get("habilitadas", Boolean.class)), cuando));
    }

    /**
     * @param plazoDecididoEn vacio si el total no cambio; si cambio, siempre posterior al anterior de esa persona, aunque la decision
     *     venga de un servicio con el reloj atrasado
     */
    public record Cambio(boolean aplicado, boolean puede, Optional<OffsetDateTime> plazoDecididoEn) {}

    /**
     * Guarda lo que decidio ese origen si es posterior a lo ultimo suyo. Primero bloquea las billeteras de la persona, el mismo
     * candado que toma cada operacion: la que esta en curso termina antes y la siguiente ya ve el cambio.
     */
    public Cambio aplicar(
            DSLContext dsl,
            UUID usuarioId,
            OrigenDeSalidas origen,
            boolean habilitadas,
            OffsetDateTime decididaEn,
            OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> {
            // Por si todavia no tiene billetera: dos origenes a la vez no pueden calcular cada uno su total.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "salidas_de_persona:" + usuarioId);
            dsl.fetch(
                    "SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = ? ORDER BY id FOR UPDATE",
                    usuarioId);
            Optional<Salidas> antes = total(dsl, usuarioId);
            boolean aplicado = dsl.execute(
                            """
                            INSERT INTO nucleo_financiero.salidas_de_persona AS actual
                                (usuario_id, origen, habilitadas, decidida_en, actualizada_en)
                            VALUES (?, ?, ?, ?::timestamptz, ?::timestamptz)
                            ON CONFLICT (usuario_id, origen) DO UPDATE
                               SET habilitadas = EXCLUDED.habilitadas, decidida_en = EXCLUDED.decidida_en,
                                   actualizada_en = EXCLUDED.actualizada_en
                             WHERE actual.decidida_en < EXCLUDED.decidida_en
                            """,
                            usuarioId,
                            origen.name(),
                            habilitadas,
                            decididaEn,
                            ahora)
                    == 1;
            boolean puede = habilitadas(dsl, usuarioId);
            if (!aplicado || antes.filter(a -> a.habilitadas() == puede).isPresent()) {
                return new Cambio(aplicado, puede, Optional.empty());
            }
            OffsetDateTime cuando = antes.map(a -> a.decididaEn().plus(1, ChronoUnit.MICROS))
                    .filter(minimo -> minimo.isAfter(decididaEn))
                    .orElse(decididaEn);
            dsl.execute(
                    """
                    UPDATE nucleo_financiero.salidas_de_persona SET plazo_decidido_en = ?::timestamptz
                     WHERE usuario_id = ? AND origen = ?
                    """,
                    cuando,
                    usuarioId,
                    origen.name());
            return new Cambio(true, puede, Optional.of(cuando));
        });
    }
}
