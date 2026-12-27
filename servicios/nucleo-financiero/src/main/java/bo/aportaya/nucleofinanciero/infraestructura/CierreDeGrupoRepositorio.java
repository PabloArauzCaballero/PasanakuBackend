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

    /**
     * SQL: el banco devolvio una entrega del grupo {@code c}, no se pago de nuevo y grupos no dijo que ya no se haga. Puede que
     * haya que pagarla, o confirmar de quien es: aca no se sabe. La misma cuenta que {@link RepartoRepositorio#devueltoSinPagar}, que aparta esa plata.
     */
    private static final String DEVUELTA_SIN_PAGAR =
            """
            EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                      JOIN nucleo_financiero.transaccion_billetera r ON r.origen_id = t.id AND r.tipo = 'REVERSO'
                     WHERE t.grupo_id = c.grupo_id AND t.tipo = 'ENTREGA_DE_FONDO' AND t.origen_tipo = 'ENTREGA_FONDO'
                       AND NOT coalesce(c.aviso -> 'sinNuevaEntrega' @> to_jsonb(t.origen_id::text), false)
                       AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera n
                                        WHERE n.origen_id = t.origen_id AND n.origen_tipo = t.origen_tipo AND n.tipo = t.tipo
                                          AND n.secuencia > t.secuencia))
            """;

    /**
     * Para Tesoreria, el mas viejo primero: los que esperan el asiento de una entrega, los que esperan que se pague de nuevo o se
     * aclare una devuelta (frena a los demas) y los que tienen plata sin dueño.
     */
    public List<CierrePorRevisar> porRevisar(DSLContext dsl, Optional<UUID> despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM (
                          SELECT c.id, c.grupo_id, c.estado, c.queda_sin_dueno, c.moneda, c.recibido_en, %s AS devuelta
                            FROM nucleo_financiero.cierre_de_grupo c) cierre
                         WHERE (estado = 'ESPERA_ENTREGAS' OR queda_sin_dueno > 0 OR devuelta)
                           AND (?::uuid IS NULL OR (recibido_en, id) >
                               (SELECT u.recibido_en, u.id FROM nucleo_financiero.cierre_de_grupo u WHERE u.id = ?))
                         ORDER BY recibido_en, id LIMIT ?
                        """
                                .formatted(DEVUELTA_SIN_PAGAR),
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        limite)
                .map(f -> new CierrePorRevisar(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        motivo(ESPERA.equals(f.get("estado", String.class)), f.get("devuelta", Boolean.class)),
                        Dinero.de(
                                f.get("queda_sin_dueno", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("recibido_en", OffsetDateTime.class)));
    }

    private static CierrePorRevisar.Motivo motivo(boolean faltaElAsiento, boolean devueltaSinPagar) {
        // Primero la devuelta: mientras no se resuelva tampoco tiene asiento, y es por donde hay que empezar.
        if (devueltaSinPagar) {
            return CierrePorRevisar.Motivo.FALTA_PAGAR_UNA_ENTREGA_DEVUELTA;
        }
        return faltaElAsiento
                ? CierrePorRevisar.Motivo.FALTA_EL_ASIENTO_DE_UNA_ENTREGA
                : CierrePorRevisar.Motivo.QUEDA_PLATA_SIN_DUENO;
    }
}
