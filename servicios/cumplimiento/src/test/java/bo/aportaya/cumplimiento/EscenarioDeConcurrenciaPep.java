package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * Lo que comparten las pruebas de concurrencia de CU-03 con el ROL REAL del servicio ({@code svc_cumplimiento}): el
 * pool de dos hilos, la barrera para que arranquen juntos, la espera por CONDICION del candado y las entradas
 * sinteticas. Datos sinteticos.
 */
abstract class EscenarioDeConcurrenciaPep extends BaseDeCumplimiento {

    protected static final int REPETICIONES = 10;
    protected static final List<String> PAPELES_AMPLIADA = List.of("CEDULA", "DOMICILIO", "INGRESOS");
    protected static final List<String> PAPELES_REFORZADA = List.of("CEDULA", "DOMICILIO", "INGRESOS", "ORIGEN_FONDOS");

    protected static ExecutorService hilos;

    @BeforeAll
    static void abrirHilos() {
        hilos = Executors.newFixedThreadPool(2);
    }

    @AfterAll
    static void cerrarHilos() {
        hilos.shutdownNow();
    }

    protected static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    /** El analista de cumplimiento: su token lleva rol BACKOFFICE, como todo operador. */
    protected static ContextoSesion analista() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    protected static EntradaDeclaracion pepNacional(UUID usuario) {
        return new EntradaDeclaracion(
                usuario,
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of());
    }

    protected EntradaDiligencia elevacion(UUID usuario, String destino, List<String> papeles, boolean dosRevisores) {
        return new EntradaDiligencia(
                ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()),
                usuario,
                destino,
                papeles,
                fixtura.usuario(),
                dosRevisores ? Optional.of(fixtura.usuario()) : Optional.empty());
    }

    protected void calificacionDeAnalista(UUID persona, String nivel, String diligencia) {
        new CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        persona,
                        nivel,
                        diligencia,
                        6,
                        BigDecimal.ZERO,
                        Optional.of(fixtura.usuario()),
                        "Analista (sintetico)",
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));
    }

    /** Corre las dos tareas a la vez y devuelve las fallas (vacio = ninguna). */
    protected static List<Throwable> aLaVez(Runnable una, Runnable otra) throws Exception {
        var barrera = new CyclicBarrier(2);
        List<Future<?>> futuros = new ArrayList<>();
        for (Runnable tarea : List.of(una, otra)) {
            futuros.add(hilos.submit(() -> {
                barrera.await(30, TimeUnit.SECONDS);
                tarea.run();
                return null;
            }));
        }
        List<Throwable> fallas = new ArrayList<>();
        for (Future<?> f : futuros) {
            try {
                f.get(60, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                fallas.add(e.getCause());
            }
        }
        return fallas;
    }

    protected String vigente(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT string_agg(nivel || '/' || nivel_dd_requerido, ',')
                          FROM cumplimiento.calificacion_riesgo_cliente
                         WHERE usuario_id = ? AND vigente_hasta IS NULL
                        """,
                        persona)
                .get(0, String.class);
    }

    /** Espera por CONDICION (no por tiempo): hasta que haya un candado consultivo pedido y no concedido. */
    protected static void esperarQueEspere(java.sql.Connection conexion, Future<?> enCurso) throws Exception {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < limite && !enCurso.isDone()) {
            try (var st = conexion.createStatement();
                    var rs = st.executeQuery(
                            "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    return;
                }
            }
            Thread.onSpinWait();
        }
        throw new AssertionError("el caso de uso no llego a esperar el candado (termino o tardo mas de 30 s)");
    }
}
