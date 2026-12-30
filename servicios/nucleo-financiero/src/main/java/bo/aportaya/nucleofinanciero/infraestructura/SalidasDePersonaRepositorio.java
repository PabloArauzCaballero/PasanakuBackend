package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.List;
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

    /** La cuota con saldo, y su pago automatico, solo la frena lo que decide cumplimiento. */
    static boolean cuotaHabilitada(DSLContext dsl, UUID usuarioId) {
        return usuarioId == null
                || Datos.comoSistema(dsl, () -> dsl.fetchOne(
                                """
                                SELECT NOT EXISTS (SELECT 1 FROM nucleo_financiero.salidas_de_persona
                                                    WHERE usuario_id = ? AND origen = 'CUMPLIMIENTO' AND NOT habilitadas)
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

    /** Lo que cuentan los plazos de pago: si puede pagar su cuota, y desde cuando. */
    public record Salidas(UUID usuarioId, boolean habilitadas, OffsetDateTime decididaEn) {}

    /** Las que siguen detenidas y las reanudadas desde {@code desde}. Con las filas tomadas: un cambio a la vez espera. */
    public List<Salidas> paraRepetir(DSLContext dsl, Optional<UUID> despuesDe, OffsetDateTime desde, int cuantas) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        SELECT usuario_id, habilitadas, plazo_decidido_en FROM nucleo_financiero.salidas_de_persona
                         WHERE origen = 'CUMPLIMIENTO' AND usuario_id > ?::uuid AND plazo_decidido_en IS NOT NULL
                           AND (NOT habilitadas OR plazo_decidido_en >= ?::timestamptz)
                         ORDER BY usuario_id LIMIT ? FOR UPDATE
                        """,
                        despuesDe.orElse(new UUID(0, 0)),
                        desde,
                        cuantas)
                .map(f -> new Salidas(
                        f.get("usuario_id", UUID.class),
                        f.get("habilitadas", Boolean.class),
                        f.get("plazo_decidido_en", OffsetDateTime.class))));
    }

    /** Como quedo avisado el plazo de esa persona; vacio si nunca se aviso. Toma la fila. */
    private static Optional<Boolean> plazoAvisado(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT habilitadas FROM nucleo_financiero.salidas_de_persona
                         WHERE usuario_id = ? AND origen = 'CUMPLIMIENTO' AND plazo_decidido_en IS NOT NULL FOR UPDATE
                        """,
                        usuarioId)
                .map(f -> f.get(0, Boolean.class));
    }

    /**
     * @param puede si puede pagar su cuota
     * @param plazoDecididoEn vacio si eso no cambio; si cambio, cuando se decidio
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
            Optional<Boolean> antes = plazoAvisado(dsl, usuarioId);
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
            boolean puede = cuotaHabilitada(dsl, usuarioId);
            if (!aplicado
                    || origen != OrigenDeSalidas.CUMPLIMIENTO
                    || antes.filter(a -> a == puede).isPresent()) {
                return new Cambio(aplicado, puede, Optional.empty());
            }
            dsl.execute(
                    """
                    UPDATE nucleo_financiero.salidas_de_persona SET plazo_decidido_en = ?::timestamptz
                     WHERE usuario_id = ? AND origen = ?
                    """,
                    decididaEn,
                    usuarioId,
                    origen.name());
            return new Cambio(true, puede, Optional.of(decididaEn));
        });
    }
}
