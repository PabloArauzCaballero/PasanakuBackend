package bo.aportaya.nucleofinanciero.infraestructura;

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

    /** Las que siguen sin salidas y las habilitadas desde {@code desde}. Con la fila tomada: un cambio a la vez espera. */
    public List<Salidas> paraRepetir(DSLContext dsl, Optional<UUID> despuesDe, OffsetDateTime desde, int cuantas) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        SELECT usuario_id, habilitadas, decidida_en FROM nucleo_financiero.salidas_de_persona
                         WHERE usuario_id > ?::uuid AND (NOT habilitadas OR decidida_en >= ?::timestamptz)
                         ORDER BY usuario_id LIMIT ? FOR UPDATE
                        """,
                        despuesDe.orElse(new UUID(0, 0)),
                        desde,
                        cuantas)
                .map(f -> new Salidas(
                        f.get("usuario_id", UUID.class),
                        f.get("habilitadas", Boolean.class),
                        f.get("decidida_en", OffsetDateTime.class))));
    }

    /**
     * Guarda el estado si la decision es posterior a la ultima aplicada. Primero bloquea las billeteras de la persona, el mismo
     * candado que toma cada operacion: la que esta en curso termina antes y la siguiente ya ve el cambio.
     *
     * @return {@code false} si habia una decision igual o mas nueva
     */
    public boolean aplicar(
            DSLContext dsl, UUID usuarioId, boolean habilitadas, OffsetDateTime decididaEn, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> {
            dsl.fetch(
                    "SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id = ? ORDER BY id FOR UPDATE",
                    usuarioId);
            return dsl.execute(
                            """
                            INSERT INTO nucleo_financiero.salidas_de_persona AS actual
                                (usuario_id, habilitadas, decidida_en, actualizada_en)
                            VALUES (?, ?, ?::timestamptz, ?::timestamptz)
                            ON CONFLICT (usuario_id) DO UPDATE
                               SET habilitadas = EXCLUDED.habilitadas, decidida_en = EXCLUDED.decidida_en,
                                   actualizada_en = EXCLUDED.actualizada_en
                             WHERE actual.decidida_en < EXCLUDED.decidida_en
                            """,
                            usuarioId,
                            habilitadas,
                            decididaEn,
                            ahora)
                    == 1;
        });
    }
}
