package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.OrigenDeSalidas;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * {@code entregas.pagos_a_persona}: si a una persona se le puede ordenar un pago. Se lee con el rol de sistema, porque quien
 * opera no ve esa fila. Leer y escribir toman el candado de la persona: el pago que se esta ordenando termina antes, y el
 * siguiente ya ve el cambio.
 */
@Repository
public class PagosAPersonaRepositorio {

    /** Dentro de la transaccion que ordena el pago. Sin fila, se puede. */
    public static boolean habilitados(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock_shared(hashtextextended(?, 0))", clave(usuarioId));
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                        SELECT NOT EXISTS (SELECT 1 FROM entregas.pagos_a_persona WHERE usuario_id = ? AND NOT habilitados)
                        """,
                        usuarioId)
                .get(0, Boolean.class));
    }

    /** @return {@code false} si habia una decision igual o mas nueva */
    public boolean aplicar(
            DSLContext dsl,
            UUID usuarioId,
            OrigenDeSalidas origen,
            boolean habilitados,
            OffsetDateTime decididaEn,
            OffsetDateTime ahora) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", clave(usuarioId));
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                                INSERT INTO entregas.pagos_a_persona AS actual
                                    (usuario_id, origen, habilitados, decidida_en, actualizada_en)
                                VALUES (?, ?, ?, ?::timestamptz, ?::timestamptz)
                                ON CONFLICT (usuario_id, origen) DO UPDATE
                                   SET habilitados = EXCLUDED.habilitados, decidida_en = EXCLUDED.decidida_en,
                                       actualizada_en = EXCLUDED.actualizada_en
                                 WHERE actual.decidida_en < EXCLUDED.decidida_en
                                """,
                                usuarioId,
                                origen.name(),
                                habilitados,
                                decididaEn,
                                ahora)
                        == 1);
    }

    private static String clave(UUID usuarioId) {
        return "pagos_a_persona:" + usuarioId;
    }
}
