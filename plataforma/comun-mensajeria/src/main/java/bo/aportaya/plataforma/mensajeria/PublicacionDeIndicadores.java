package bo.aportaya.plataforma.mensajeria;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tableros (CU-98) · el trabajo de calculo que faltaba, del lado de cada servicio dueño: corre sus
 * {@link CalculadorDeIndicadores} sobre los periodos CERRADOS y publica cada valor por outbox
 * ({@code <esquema>.indicador_calculado}); {@code auditoria} lo guarda en {@code indicador_kpi}.
 *
 * <p>Del mes en curso publica ademas, como provisorias, solo las cantidades que se pueden recalcular.
 *
 * <p>Existe solo en los servicios que declaran un calculador (lo registra {@link ConfiguracionMensajeria}). Una
 * transaccion por periodo: si uno falla, los demas se publican igual y el que fallo se reintenta las noches
 * siguientes (en {@code auditoria}, repetir un periodo no pisa nada).
 */
public class PublicacionDeIndicadores {

    private static final Logger LOG = LoggerFactory.getLogger(PublicacionDeIndicadores.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000c9");

    /**
     * Cada noche se vuelve a publicar la ultima semana: un dia en que el servicio estuvo caido aparece al siguiente, sin
     * que nadie lo pida. Lo que ya estaba guardado no cambia, y una foto del momento (un saldo de hoy) no se inventa hacia
     * atras: sale SIN_HISTORIA y ese dia queda como hueco.
     */
    public static final int DIAS_QUE_RECUPERA = 7;

    /** El candado que comparten el disparo diario y el relleno del arranque. */
    static final String CANDADO = "indicadores-diarios";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final PublicadorDeIndicadores publicador;
    private final List<CalculadorDeIndicadores> calculadores;
    private final Reloj reloj;
    private final int mesesDeRelleno;
    private final int diasDeRelleno;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public PublicacionDeIndicadores(
            Datos datos,
            TransactionTemplate transaccion,
            PublicadorDeIndicadores publicador,
            List<CalculadorDeIndicadores> calculadores,
            Reloj reloj,
            int mesesDeRelleno,
            int diasDeRelleno) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.publicador = publicador;
        this.calculadores = List.copyOf(calculadores);
        this.reloj = reloj;
        this.mesesDeRelleno = mesesDeRelleno;
        this.diasDeRelleno = diasDeRelleno;
    }

    @Scheduled(cron = "${aportaya.indicadores.cron:0 15 2 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = CANDADO, lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void diario() {
        calculadores.stream()
                .map(CalculadorDeIndicadores::diasDeMaduracion)
                .distinct()
                .forEach(espera -> publicarTodos(
                        PeriodoDeTablero.cerradosEnLosUltimos(
                                DIAS_QUE_RECUPERA, reloj.hoy().minusDays(espera)),
                        calculadores.stream()
                                .filter(c -> c.diasDeMaduracion() == espera)
                                .toList()));
        publicarEnCurso();
    }

    /**
     * El mes en curso: solo cantidades reconstruibles de lo que no necesita madurar, y nunca un motivo de sin dato (el
     * periodo no termino). Si ademas el indicador exige un minimo de personas, lo descarta {@code auditoria}, que es
     * quien tiene la definicion. Una transaccion por calculador: el que no sepa medir un mes abierto no tapa al resto.
     */
    private void publicarEnCurso() {
        PeriodoDeTablero periodo = PeriodoDeTablero.mesEnCurso(reloj.hoy());
        for (CalculadorDeIndicadores calculador : calculadores) {
            if (calculador.diasDeMaduracion() != 0) {
                continue;
            }
            ContextoSesion ctx = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            try {
                transaccion.executeWithoutResult(estado -> datos.conContexto(ctx, dsl -> {
                    calculador.calcular(dsl, periodo).stream()
                            .filter(PublicacionDeIndicadores::saleEnCurso)
                            .forEach(c -> publicador.publicar(
                                    dsl,
                                    c,
                                    periodo.codigo(),
                                    true,
                                    UUID.fromString(ctx.traza().id())));
                    return null;
                }));
            } catch (RuntimeException fallo) {
                LOG.warn(
                        "indicadores del mes en curso no publicados: {}",
                        fallo.getClass().getSimpleName());
            }
        }
    }

    private static boolean saleEnCurso(CalculadorDeIndicadores.Calculado c) {
        return c.reconstruible()
                && !c.soloLibro()
                && (c.personas() == null || !c.personas().esSaldo())
                && c.indicador().unidad() == Indicador.Unidad.CONTEO
                && c.indicador().valor() != null;
    }

    /** Relleno al arrancar (0 por omision): en dev y TEST, para que el tablero tenga serie con la base sembrada. */
    public void rellenar() {
        rellenar(() -> true);
    }

    /** {@code seguir} se consulta antes de cada periodo: apagando, no se empieza otro. */
    void rellenar(BooleanSupplier seguir) {
        if (hayRelleno()) {
            publicarTodos(PeriodoDeTablero.relleno(reloj.hoy(), mesesDeRelleno, diasDeRelleno), calculadores, seguir);
        }
    }

    boolean hayRelleno() {
        return mesesDeRelleno > 0 || diasDeRelleno > 0;
    }

    /** Publica un periodo. Devuelve cuantos indicadores emitio (los que no tienen valor no se emiten). */
    public int publicar(PeriodoDeTablero periodo) {
        return publicar(periodo, calculadores);
    }

    private int publicar(PeriodoDeTablero periodo, List<CalculadorDeIndicadores> cuales) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        Integer emitidos = transaccion.execute(estado -> datos.conContexto(ctx, dsl -> {
            int n = 0;
            for (CalculadorDeIndicadores calculador : cuales) {
                for (CalculadorDeIndicadores.Calculado c : calculador.calcular(dsl, periodo)) {
                    // Periodos cerrados: definitivos (ambiguedad A7 del trabajo tableros-por-rol).
                    if (publicador.publicar(
                            dsl,
                            c,
                            periodo.codigo(),
                            false,
                            UUID.fromString(ctx.traza().id()))) {
                        n++;
                    }
                }
            }
            return n;
        }));
        return emitidos == null ? 0 : emitidos;
    }

    private void publicarTodos(List<PeriodoDeTablero> periodos, List<CalculadorDeIndicadores> cuales) {
        publicarTodos(periodos, cuales, () -> true);
    }

    private void publicarTodos(
            List<PeriodoDeTablero> periodos, List<CalculadorDeIndicadores> cuales, BooleanSupplier seguir) {
        int total = 0;
        int hechos = 0;
        for (PeriodoDeTablero p : periodos) {
            if (!seguir.getAsBoolean()) {
                break;
            }
            hechos++;
            try {
                total += publicar(p, cuales);
            } catch (RuntimeException fallo) {
                // Codigos y periodos, nunca valores ni personas (regla 90.2.1).
                LOG.warn(
                        "indicadores del periodo {} no publicados: {}",
                        p.codigo(),
                        fallo.getClass().getSimpleName());
            }
        }
        LOG.info("indicadores: {} emitidos en {} periodo(s)", total, hechos);
    }
}
