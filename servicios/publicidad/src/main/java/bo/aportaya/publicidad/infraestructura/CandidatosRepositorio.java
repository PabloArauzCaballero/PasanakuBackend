package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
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

/** Quienes compiten por un espacio ahora mismo, y lo que hace falta saber para elegir. */
@Component
public class CandidatosRepositorio {

    /**
     * Los anuncios vivos de un espacio, con lo que su conjunto ya gasto hoy. «Vivo» es: campana ACTIVA y dentro de sus
     * fechas, cuenta ACTIVA y pieza APROBADA. Un conjunto AGOTADO entra: se agota por un dia, y lo que decide es lo
     * gastado hoy.
     *
     * <p>Van **dos consultas y no una**, y la razon es la que hace que este caso de uso
     * no sobregaste. Bajo READ COMMITTED, {@code FOR UPDATE} vuelve a leer la fila
     * bloqueada cuando el candado se libera, pero el resto de la consulta se queda con
     * la foto del comienzo: la suma de impresiones seguiria siendo la de antes de que
     * la otra transaccion cometiera. Bloquear primero y sumar despues, en una sentencia
     * nueva, es lo que hace que la segunda entrega vea lo que gasto la primera. Lo mismo vale para el tope por persona.
     *
     * <p>El gasto del dia no se guarda en una columna a proposito: un contador seria un
     * candado sobre el conjunto entero, y aca las entregas son concurrentes por
     * definicion.
     */
    public List<EnCarrera> vivos(DSLContext dsl, UUID espacioId, OffsetDateTime ahora, LocalDate dia) {
        var filas = dsl.resultQuery(
                        """
                        SELECT a.id            AS anuncio_id,
                               a.estado        AS estado_anuncio,
                               cj.id           AS conjunto_id,
                               cj.modelo_puja  AS modelo_puja,
                               cj.puja_maxima  AS puja_maxima,
                               cj.presupuesto_diario AS presupuesto_diario,
                               cj.tope_por_persona_dia AS tope,
                               s.criterios->>'publico' AS publico,
                               p.url_recurso   AS recurso,
                               c.presupuesto_total - c.presupuesto_consumido AS queda_del_total,
                               cu.limite_gasto_mensual
                                 - CASE WHEN cu.mes_consumido = ? THEN cu.saldo_consumido_mes ELSE 0 END AS queda_del_mes
                          FROM publicidad.anuncio a
                          JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                          JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                          JOIN publicidad.cuenta_publicitaria cu
                            ON cu.id = c.cuenta_publicitaria_id AND cu.moneda = cj.moneda
                          JOIN publicidad.pieza_creativa p ON p.id = a.pieza_creativa_id
                          JOIN publicidad.segmento_audiencia s ON s.id = cj.segmento_audiencia_id
                         WHERE cj.espacio_publicitario_id = ?
                           AND cj.estado IN ('ACTIVO', 'AGOTADO')
                           AND c.estado = 'ACTIVA'
                           AND c.fecha_inicio <= ?::timestamptz
                           AND (c.fecha_fin IS NULL OR c.fecha_fin > ?::timestamptz)
                           AND cu.estado = 'ACTIVA'
                           AND p.estado_moderacion = 'APROBADA'
                           AND a.estado IN ('PROGRAMADO', 'EN_ENTREGA')
                         ORDER BY cj.id, a.id
                         FOR UPDATE OF cj
                        """,
                        YearMonth.from(dia).toString(),
                        espacioId,
                        ahora,
                        ahora)
                .fetch();

        return filas.map(f -> new EnCarrera(
                new Candidato(
                        f.get("anuncio_id", UUID.class),
                        f.get("conjunto_id", UUID.class),
                        f.get("modelo_puja", String.class),
                        f.get("puja_maxima", BigDecimal.class),
                        f.get("presupuesto_diario", BigDecimal.class),
                        gastadoHoy(dsl, f.get("conjunto_id", UUID.class), dia),
                        f.get("queda_del_total", BigDecimal.class),
                        Optional.ofNullable(f.get("queda_del_mes", BigDecimal.class))),
                "EN_ENTREGA".equals(f.get("estado_anuncio", String.class)),
                PublicoDeAnuncio.de(f.get("publico", String.class)),
                Optional.ofNullable(f.get("tope", Integer.class)),
                f.get("recurso", String.class)));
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

    /** Cuantas veces vio hoy esta persona los anuncios de un conjunto. */
    public int vistasDeHoy(DSLContext dsl, UUID conjuntoId, UUID usuarioId, LocalDate dia) {
        return dsl.resultQuery(
                        """
                        SELECT count(*)::int AS vistas
                          FROM publicidad.impresion_anuncio i
                          JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                         WHERE a.conjunto_anuncios_id = ? AND i.usuario_id = ?
                           AND i.mostrada_en >= ?::timestamptz AND i.mostrada_en < ?::timestamptz
                        """,
                        conjuntoId,
                        usuarioId,
                        dia.atStartOfDay(Reloj.ZONA).toOffsetDateTime(),
                        dia.plusDays(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime())
                .fetchOne(f -> f.get("vistas", Integer.class));
    }

    /** Si la persona ya compro en la tienda: cuenta la compra pagada o entregada, no la que fallo. */
    public boolean comproEnLaTienda(DSLContext dsl, UUID usuarioId) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM publicidad.compra_a_aliado
                         WHERE comprada_por = ? AND estado IN ('ENTREGA_CONFIRMADA', 'PAGADA') LIMIT 1
                        """,
                        usuarioId)
                .isEmpty();
    }

    /**
     * @param ocupaLugar ya se esta turnando: cuenta para la capacidad del espacio
     * @param publico vacio si el criterio guardado no es uno que el servicio sepa comprobar
     */
    public record EnCarrera(
            Candidato candidato,
            boolean enEntrega,
            Optional<PublicoDeAnuncio> publico,
            Optional<Integer> topePorPersonaDia,
            String recurso) {

        /** Quien ya no puede pagar otra vista en todo el mes no le quita el lugar a otro. Agotar el dia si lo conserva. */
        public boolean ocupaLugar() {
            return enEntrega && candidato.alcanzaElMes();
        }
    }
}
