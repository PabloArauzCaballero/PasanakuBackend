package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 · REV-6 R6-10 y R6-11, con el ROL REAL del servicio ({@code svc_cumplimiento}) y carreras de verdad: dos hilos,
 * dos conexiones, una barrera para que arranquen juntos. Datos sinteticos.
 */
class CU03ConcurrenciaRolRealTest extends BaseDeCumplimiento {

    private static final int REPETICIONES = 10;
    private static final List<String> PAPELES_AMPLIADA = List.of("CEDULA", "DOMICILIO", "INGRESOS");
    private static final List<String> PAPELES_REFORZADA = List.of("CEDULA", "DOMICILIO", "INGRESOS", "ORIGEN_FONDOS");

    private static ExecutorService hilos;

    @BeforeAll
    static void abrirHilos() {
        hilos = Executors.newFixedThreadPool(2);
    }

    @AfterAll
    static void cerrarHilos() {
        hilos.shutdownNow();
    }

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    /** El analista de cumplimiento: su token lleva rol BACKOFFICE, como todo operador. */
    private static ContextoSesion analista() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static EntradaDeclaracion pepNacional(UUID usuario) {
        return new EntradaDeclaracion(
                usuario,
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of());
    }

    private EntradaDiligencia elevacion(UUID usuario, String destino, List<String> papeles, boolean dosRevisores) {
        return new EntradaDiligencia(
                ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()),
                usuario,
                destino,
                papeles,
                fixtura.usuario(),
                dosRevisores ? Optional.of(fixtura.usuario()) : Optional.empty());
    }

    private void calificacionDeAnalista(UUID persona, String nivel, String diligencia) {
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
    private static List<Throwable> aLaVez(Runnable una, Runnable otra) throws Exception {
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

    private String vigente(UUID persona) {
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

    @Test
    @DisplayName(
            "REV-6 R6-10 · con svc_cumplimiento, dos declaraciones PEP simultaneas de la misma persona (x10): ninguna falla y queda una sola vigente")
    void dosDeclaracionesSimultaneas() throws Exception {
        for (int i = 0; i < REPETICIONES; i++) {
            ContextoSesion persona = contexto();
            calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

            var fallas = aLaVez(
                    () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)),
                    () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)));

            assertThat(fallas).as("repeticion %d", i).isEmpty();
            assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/REFORZADA");
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND tipo = 'REFORZADA'",
                            persona.usuarioId()))
                    .as("repeticion %d", i)
                    .isEqualTo(1);
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                            persona.usuarioId()))
                    .as("repeticion %d", i)
                    .isEqualTo(2);
        }
    }

    @Test
    @DisplayName(
            "REV-6 R6-10 · con svc_cumplimiento, el analista eleva a AMPLIADA (CU-02) mientras la persona se declara 'no PEP' (x10): la diligencia nunca baja")
    void analistaYAutodeclaracionSimultaneas() throws Exception {
        for (int i = 0; i < REPETICIONES; i++) {
            ContextoSesion persona = contexto();
            calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

            var fallas = aLaVez(
                    () -> comoServicio(() -> diligenciaCU.ejecutar(
                            elevacion(persona.usuarioId(), "AMPLIADA", PAPELES_AMPLIADA, false), analista())),
                    () -> comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(persona.usuarioId()), persona)));

            assertThat(fallas).as("repeticion %d", i).isEmpty();
            // Cualquiera sea el orden, lo que subio el analista queda: MEDIO/AMPLIADA, nunca SIMPLIFICADA.
            assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("MEDIO/AMPLIADA");
        }
    }

    @Test
    @DisplayName(
            "REV-6 R6-11 · con svc_cumplimiento, el analista eleva a REFORZADA a un PEP con una diligencia vieja COMPLETA de un revisor: sin 500, la vieja queda intacta")
    void elevarConDiligenciaViejaDeUnRevisor() {
        UUID persona = fixtura.usuario();
        var repositorio = new DiligenciaRepositorio();
        UUID vieja = repositorio.abrir(
                dslFixtura,
                persona,
                "AMPLIADA",
                "EN_PROCESO",
                "[]",
                "[]",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(30));
        repositorio.completar(
                dslFixtura,
                vieja,
                fixtura.usuario(),
                Optional.empty(),
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(29));
        // La persona queda PEP despues (sin pasar por CU-03, que ya abriria la REFORZADA por su cuenta).
        new DeclaracionPepRepositorio()
                .declarar(
                        dslFixtura,
                        persona,
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Director de area"),
                        Optional.of("Ministerio de Economia"),
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));

        // Antes: `elevarTipo` reetiquetaba TODAS sus diligencias; la vieja COMPLETA de un revisor violaba R-UIF-10 →
        // 500.
        var salida = comoServicio(
                () -> diligenciaCU.ejecutar(elevacion(persona, "REFORZADA", PAPELES_REFORZADA, true), analista()));

        assertThat(salida.estado()).isEqualTo("COMPLETA");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT string_agg(tipo || ':' || estado || ':dos=' || (segunda_revision_por IS NOT NULL), ',' ORDER BY iniciada_en) FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                                persona)
                        .get(0, String.class))
                .isEqualTo("AMPLIADA:COMPLETA:dos=false,REFORZADA:COMPLETA:dos=true");
    }
}
