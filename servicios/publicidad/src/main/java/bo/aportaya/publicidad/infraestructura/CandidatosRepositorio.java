package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.SubastaDelEspacio.Candidato;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Quienes compiten por un espacio ahora mismo, y lo que a cada uno le queda del dia. */
@Component
public class CandidatosRepositorio {

    /**
     * Los anuncios que compiten por un espacio, con lo que su conjunto ya gasto hoy.
     *
     * <p>Van **dos consultas y no una**, y la razon es la que hace que este caso de uso
     * no sobregaste. Bajo READ COMMITTED, {@code FOR UPDATE} vuelve a leer la fila
     * bloqueada cuando el candado se libera, pero el resto de la consulta se queda con
     * la foto del comienzo: la suma de impresiones seguiria siendo la de antes de que
     * la otra transaccion cometiera. Bloquear primero y sumar despues, en una sentencia
     * nueva, es lo que hace que la segunda entrega vea lo que gasto la primera.
     *
     * <p>El gasto del dia no se guarda en una columna: un contador seria un candado sobre el conjunto entero.
     */
    public List<Candidato> candidatos(DSLContext dsl, UUID espacioId, LocalDate dia) {
        var enCarrera = dsl.resultQuery(
                        """
                        SELECT a.id            AS anuncio_id,
                               cj.id           AS conjunto_id,
                               cj.modelo_puja  AS modelo_puja,
                               cj.puja_maxima  AS puja_maxima,
                               cj.presupuesto_diario AS presupuesto_diario,
                               c.presupuesto_total - c.presupuesto_consumido AS queda_del_total,
                               cta.limite_gasto_mensual
                                 - CASE WHEN cta.mes_consumido = ? THEN cta.saldo_consumido_mes ELSE 0 END AS queda_del_mes
                          FROM publicidad.anuncio a
                          JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                          JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                          JOIN publicidad.cuenta_publicitaria cta
                            ON cta.id = c.cuenta_publicitaria_id AND cta.moneda = cj.moneda
                         WHERE cj.espacio_publicitario_id = ?
                           AND cj.estado = 'ACTIVO'
                           AND c.estado = 'ACTIVA'
                           AND a.estado IN ('PROGRAMADO', 'EN_ENTREGA')
                         ORDER BY cj.puja_maxima DESC, a.id
                         FOR UPDATE OF cj
                        """,
                        YearMonth.from(dia).toString(),
                        espacioId)
                .fetch();

        return enCarrera.map(f -> new Candidato(
                f.get("anuncio_id", UUID.class),
                f.get("conjunto_id", UUID.class),
                f.get("modelo_puja", String.class),
                f.get("puja_maxima", BigDecimal.class),
                f.get("presupuesto_diario", BigDecimal.class),
                gastadoHoy(dsl, f.get("conjunto_id", UUID.class), dia),
                f.get("queda_del_total", BigDecimal.class),
                Optional.ofNullable(f.get("queda_del_mes", BigDecimal.class))));
    }

    /**
     * Lo que se le puede cobrar a un toque: el menor resto entre el dia, el total de la campana y el mes de la cuenta.
     *
     * <p>Bloquea el conjunto, la campana y la cuenta, en el mismo orden que el cargo: dos toques a la vez no leen el
     * mismo resto ni se esperan entre si. Lo del dia se suma en otra sentencia, ya con el conjunto bloqueado.
     */
    public BigDecimal quedaParaUnToque(DSLContext dsl, EntregaRepositorio.Origen origen, LocalDate dia) {
        BigDecimal delDia = importe(
                        dsl,
                        "SELECT presupuesto_diario FROM publicidad.conjunto_anuncios WHERE id = ? FOR UPDATE",
                        origen.conjuntoId())
                .subtract(gastadoHoy(dsl, origen.conjuntoId(), dia));
        BigDecimal delTotal = importe(
                dsl,
                """
                SELECT presupuesto_total - presupuesto_consumido FROM publicidad.campana_publicitaria
                 WHERE id = ? FOR UPDATE
                """,
                origen.campanaId());
        String mes = YearMonth.from(dia).toString();
        // Sin limite no hay resto que mirar (NULL). Si la cuenta ya esta en un mes posterior, el toque llego tarde:
        // cero.
        BigDecimal delMes = importe(
                dsl,
                """
                SELECT CASE WHEN mes_consumido > ? THEN 0
                            ELSE limite_gasto_mensual
                                 - CASE WHEN mes_consumido = ? THEN saldo_consumido_mes ELSE 0 END END
                  FROM publicidad.cuenta_publicitaria WHERE id = ? FOR UPDATE
                """,
                mes,
                mes,
                origen.cuentaPublicitariaId());
        BigDecimal queda = delDia.min(delTotal);
        return (delMes == null ? queda : queda.min(delMes)).max(BigDecimal.ZERO);
    }

    private static BigDecimal importe(DSLContext dsl, String consulta, Object... parametros) {
        return dsl.fetchOne(consulta, parametros).get(0, BigDecimal.class);
    }

    /**
     * Lo que un conjunto gasto hoy: la suma de sus impresiones y sus clics.
     *
     * <p>Los dos bordes del dia viajan como instantes en la zona del negocio ({@link Reloj#ZONA}), no como {@code ?::date}:
     * asi la frontera la decidia la zona de la JVM, y entre las 20:00 y la medianoche el presupuesto diario se reiniciaba.
     *
     * <p>Un toque cuenta en el dia en que se toca, no en el de la vista: es el mismo que mira la factura.
     *
     * <p>Las impresiones y los clics se suman por separado a proposito: con un
     * {@code LEFT JOIN} y las dos sumas en la misma consulta, una impresion con dos clics
     * se contaba dos veces.
     */
    private BigDecimal gastadoHoy(DSLContext dsl, UUID conjuntoId, LocalDate dia) {
        OffsetDateTime desde = dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        OffsetDateTime hasta = dia.plusDays(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();

        BigDecimal impresiones = dsl.resultQuery(
                        """
                        SELECT COALESCE(SUM(i.costo), 0) AS gastado
                          FROM publicidad.impresion_anuncio i
                          JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                         WHERE a.conjunto_anuncios_id = ?
                           AND i.mostrada_en >= ?::timestamptz AND i.mostrada_en < ?::timestamptz
                        """,
                        conjuntoId,
                        desde,
                        hasta)
                .fetchOne(f -> f.get("gastado", BigDecimal.class));

        BigDecimal clics = dsl.resultQuery(
                        """
                        SELECT COALESCE(SUM(cl.costo), 0) AS gastado
                          FROM publicidad.clic_anuncio cl
                          JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
                          JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                         WHERE a.conjunto_anuncios_id = ?
                           AND cl.clic_en >= ?::timestamptz AND cl.clic_en < ?::timestamptz
                        """,
                        conjuntoId,
                        desde,
                        hasta)
                .fetchOne(f -> f.get("gastado", BigDecimal.class));

        return impresiones.add(clics);
    }
}
