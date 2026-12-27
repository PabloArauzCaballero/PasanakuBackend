package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.CierrePorRevisar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-215 · los grupos que terminaron: su aviso guardado, y lo que les queda sin dueño (R-BIL-52). */
@Component
public class CierreDeGrupoRepositorio {

    public static final String ESPERA = "ESPERA_ENTREGAS";
    public static final String REPARTIDO = "REPARTIDO";

    /** {@code aviso}: el JSON con que llego. */
    public record Cierre(String estado, String aviso) {}

    /** Guarda el aviso. Falso si ya habia uno de ese grupo: no lo cambia. */
    public boolean recibir(DSLContext dsl, UUID grupoId, Moneda moneda, String aviso) {
        return dsl.execute(
                        """
                INSERT INTO nucleo_financiero.cierre_de_grupo
                    (grupo_id, estado, aviso, queda_sin_dueno, moneda, recibido_en, revisado_en)
                VALUES (?, 'ESPERA_ENTREGAS', ?::jsonb, 0, ?, clock_timestamp(), clock_timestamp())
                ON CONFLICT (grupo_id) DO NOTHING
                """,
                        grupoId,
                        aviso,
                        moneda.name())
                == 1;
    }

    /** El aviso con lo que trajo otro posterior: se vuelve a calcular lo que falta. Con la fila tomada. */
    public void corregir(DSLContext dsl, UUID grupoId, String aviso) {
        dsl.execute(
                "UPDATE nucleo_financiero.cierre_de_grupo SET aviso = ?::jsonb, estado = 'ESPERA_ENTREGAS' WHERE grupo_id = ?",
                aviso,
                grupoId);
    }

    /** Tomado: una sola vuelta a la vez por grupo. Va antes que las billeteras. */
    public Optional<Cierre> tomar(DSLContext dsl, UUID grupoId) {
        return dsl.fetchOptional(
                        "SELECT estado, aviso::text AS aviso FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ? FOR UPDATE",
                        grupoId)
                .map(f -> new Cierre(f.get("estado", String.class), f.get("aviso", String.class)));
    }

    public void revisado(DSLContext dsl, UUID grupoId, String estado, Dinero queda) {
        dsl.execute(
                """
                UPDATE nucleo_financiero.cierre_de_grupo
                   SET estado = ?, queda_sin_dueno = ?, revisado_en = clock_timestamp() WHERE grupo_id = ?
                """,
                estado,
                queda.monto(),
                grupoId);
    }

    /**
     * Los grupos que hay que volver a mirar, desde el siguiente a ese: los que esperan algo y aquellos cuya billetera se movio
     * despues de la ultima vuelta. Los diez minutos cubren un movimiento que empezo antes y se confirmo despues.
     */
    public List<UUID> porMirar(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT c.grupo_id FROM nucleo_financiero.cierre_de_grupo c
                         WHERE c.grupo_id > ?
                           AND (c.estado = 'ESPERA_ENTREGAS'
                             OR EXISTS (SELECT 1 FROM nucleo_financiero.reparto_del_cierre r
                                         WHERE r.grupo_id = c.grupo_id AND r.estado = 'PENDIENTE')
                             OR EXISTS (SELECT 1 FROM nucleo_financiero.cuenta_billetera b
                                          JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = b.id
                                         WHERE b.grupo_id = c.grupo_id AND b.tipo = 'GRUPO'
                                           AND m.registrado_en > c.revisado_en - interval '10 minutes'))
                         ORDER BY c.grupo_id LIMIT ?
                        """,
                        despuesDe,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    /** Para Tesoreria: los que esperan el asiento de una entrega y los que tienen plata sin dueño, el mas viejo primero. */
    public List<CierrePorRevisar> porRevisar(DSLContext dsl, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT id, grupo_id, estado, queda_sin_dueno, moneda, recibido_en
                          FROM nucleo_financiero.cierre_de_grupo
                         WHERE (estado = 'ESPERA_ENTREGAS' OR queda_sin_dueno > 0)
                           AND (?::uuid IS NULL OR (recibido_en, id) >
                               (SELECT u.recibido_en, u.id FROM nucleo_financiero.cierre_de_grupo u WHERE u.id = ?))
                         ORDER BY recibido_en, id LIMIT ?
                        """,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(f -> new CierrePorRevisar(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        ESPERA.equals(f.get("estado", String.class))
                                ? CierrePorRevisar.Motivo.FALTA_EL_ASIENTO_DE_UNA_ENTREGA
                                : CierrePorRevisar.Motivo.QUEDA_PLATA_SIN_DUENO,
                        Dinero.de(
                                f.get("queda_sin_dueno", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("recibido_en", OffsetDateTime.class)));
    }
}
