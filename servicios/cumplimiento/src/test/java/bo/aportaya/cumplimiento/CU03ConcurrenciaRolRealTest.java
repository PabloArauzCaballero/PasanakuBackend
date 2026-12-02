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
            "concurrencia: REV-6 R6-10 · con svc_cumplimiento, dos declaraciones PEP simultaneas de la misma persona (x10): ninguna falla y queda una sola vigente")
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

    /**
     * Intercalado determinista de R6-12: una conexion propia (dueno de la base) toma el MISMO candado que
     * {@code vigenteParaCambiar}; el caso de uso entra, toma su instante y queda esperando; recien entonces la conexion
     * abre una vigente nueva con {@code clock_timestamp()} (posterior a la entrada del caso de uso) y confirma. Asi se
     * reproduce siempre «llego segundo y la vigente empieza despues de que entre», sin depender del azar.
     */
    private Throwable conVigenteAbiertaMientrasEspera(UUID persona, String nivel, String diligencia, Runnable casoDeUso)
            throws Exception {
        try (var conexion = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try (var tomar = conexion.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                tomar.setString(1, "calificacion_riesgo:" + persona);
                tomar.execute();
            }
            Future<?> enCurso = hilos.submit(casoDeUso);
            esperarQueEspere(conexion, enCurso);
            // Cerrar y abrir en DOS sentencias, como lo hace el repositorio: en una sola (CTE) el EXCLUDE veria las
            // dos filas a la vez.
            try (var cerrar = conexion.prepareStatement(
                    """
                    UPDATE cumplimiento.calificacion_riesgo_cliente SET vigente_hasta = clock_timestamp()
                     WHERE usuario_id = ? AND vigente_hasta IS NULL
                    """)) {
                cerrar.setObject(1, persona);
                cerrar.execute();
            }
            try (var abrir = conexion.prepareStatement(
                    """
                    INSERT INTO cumplimiento.calificacion_riesgo_cliente
                      (id, usuario_id, nivel, puntaje_total, nivel_dd_requerido, periodicidad_revision_meses,
                       vigente_desde, proxima_revision, es_automatica, motivo_cambio)
                    VALUES (gen_random_uuid(), ?, ?, 0, ?, 6, clock_timestamp(), current_date + 180, false,
                            'Analista simultaneo (sintetico)')
                    """)) {
                abrir.setObject(1, persona);
                abrir.setString(2, nivel);
                abrir.setString(3, diligencia);
                abrir.execute();
            }
            conexion.commit();
            try {
                enCurso.get(60, TimeUnit.SECONDS);
                return null;
            } catch (java.util.concurrent.ExecutionException e) {
                return e.getCause();
            }
        }
    }

    /** Espera por CONDICION (no por tiempo): hasta que haya un candado consultivo pedido y no concedido. */
    private static void esperarQueEspere(java.sql.Connection conexion, Future<?> enCurso) throws Exception {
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

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, la persona se declara PEP y espera mientras un analista abre otra vigente: la declaracion NO se pierde")
    void declaracionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

        Throwable falla = conVigenteAbiertaMientrasEspera(
                persona.usuarioId(),
                "MEDIO",
                "AMPLIADA",
                () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)));

        assertThat(falla).isNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND es_pep",
                        persona.usuarioId()))
                .isEqualTo(1);
        // Sobre lo que dejo el analista (MEDIO/AMPLIADA), la declaracion sube: ALTO/REFORZADA.
        assertThat(vigente(persona.usuarioId())).isEqualTo("ALTO/REFORZADA");
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, el analista (CU-02) espera mientras se abre otra vigente: su elevacion NO se pierde")
    void elevacionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

        Throwable falla = conVigenteAbiertaMientrasEspera(
                persona.usuarioId(),
                "MEDIO",
                "ESTANDAR",
                () -> comoServicio(() -> diligenciaCU.ejecutar(
                        elevacion(persona.usuarioId(), "AMPLIADA", PAPELES_AMPLIADA, false), analista())));

        assertThat(falla).isNull();
        assertThat(vigente(persona.usuarioId())).isEqualTo("MEDIO/AMPLIADA");
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, carrera real x20: el analista sube a CONTINUA mientras la persona se declara PEP; ninguna declaracion se pierde, nada baja y ninguna falla es de concurrencia")
    void carreraAdversariaAmbosEscriben() throws Exception {
        int ambosEscribieron = 0;
        int rechazosDeNegocio = 0;
        for (int i = 0; i < 20; i++) {
            ContextoSesion persona = contexto();
            calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

            // REV-6 R6-14: las entradas se arman ANTES de la barrera. Armarlas adentro creaba dos usuarios en el hilo
            // de
            // CU-02 y lo atrasaba siempre: la declaracion ganaba las 20 y «ambos escriben» nunca ocurria.
            var pedido = elevacion(persona.usuarioId(), "CONTINUA", PAPELES_REFORZADA, true);
            var operador = analista();
            var declaracion = pepNacional(persona.usuarioId());
            var fallas = aLaVez(
                    () -> comoServicio(() -> diligenciaCU.ejecutar(pedido, operador)),
                    () -> comoServicio(() -> pepCU.ejecutar(declaracion, persona)));

            // La declaracion PEP NUNCA se pierde.
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND es_pep",
                            persona.usuarioId()))
                    .as("repeticion %d: la declaracion PEP no se pierde", i)
                    .isEqualTo(1);
            if (fallas.isEmpty()) {
                // El analista entro primero: CONTINUA queda, y la declaracion sube el nivel. Nada baja.
                assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/CONTINUA");
                ambosEscribieron++;
            } else {
                // La declaracion entro primero: la persona ya es PEP y R-UIF-10 (tg_ddd_pep) exige exactamente
                // REFORZADA, asi que elevar a CONTINUA se rechaza IGUAL que en serie. Es la unica falla admitida: ni
                // rango
                // invertido, ni EXCLUDE, ni la declaracion perdida.
                assertThat(fallas).as("repeticion %d", i).hasSize(1);
                assertThat(fallas.get(0))
                        .as("repeticion %d", i)
                        .hasStackTraceContaining("R-UIF-10: un PEP exige debida diligencia REFORZADA");
                assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/REFORZADA");
                rechazosDeNegocio++;
            }
        }
        System.out.println("R6-12 carrera x20: ambos escribieron=" + ambosEscribieron
                + " rechazo de negocio (R-UIF-10)=" + rechazosDeNegocio);
        assertThat(ambosEscribieron + rechazosDeNegocio).isEqualTo(20);
        // La carrera tiene que ejercitar de verdad el orden en que los dos escriben (R6-14).
        assertThat(ambosEscribieron).as("veces en que escribieron los dos").isGreaterThan(0);
    }

    /** Fotos de beneficiarios de la persona: "vigentes/total". */
    private String fotos(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*) FILTER (WHERE sustituido_en IS NULL) || '/' || count(*)
                          FROM cumplimiento.beneficiario_final WHERE usuario_id = ?
                        """,
                        persona)
                .get(0, String.class);
    }

    private static EntradaDeclaracion conUnBeneficiario(UUID usuario, String nombre) {
        return new EntradaDeclaracion(
                usuario,
                false,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                List.of(new bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal(
                        nombre, "0000021", false, Optional.empty())));
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-13 · con svc_cumplimiento, la re-declaracion que espera el candado sustituye filas registradas DESPUES de que empezo: no se pierde")
    void redeclaracionQueEsperaNoSePierde() throws Exception {
        ContextoSesion persona = contexto();
        comoServicio(() -> pepCU.ejecutar(conUnBeneficiario(persona.usuarioId(), "Primera"), persona));
        var redeclaracion = conUnBeneficiario(persona.usuarioId(), "Tercera");

        Throwable falla;
        try (var conexion = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            conexion.setAutoCommit(false);
            try (var tomar = conexion.prepareStatement("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                tomar.setString(1, "beneficiario_final:" + persona.usuarioId());
                tomar.execute();
            }
            // La re-declaracion EMPIEZA ahora (su now() queda fijo) y se queda esperando el candado.
            Future<?> enCurso = hilos.submit(() -> comoServicio(() -> pepCU.ejecutar(redeclaracion, persona)));
            esperarQueEspere(conexion, enCurso);
            // Otra re-declaracion «gano»: sustituye lo vigente y registra su foto con la hora REAL, posterior.
            try (var otra = conexion.prepareStatement(
                    """
                    UPDATE cumplimiento.beneficiario_final SET sustituido_en = clock_timestamp()
                     WHERE usuario_id = ? AND sustituido_en IS NULL
                    """)) {
                otra.setObject(1, persona.usuarioId());
                otra.execute();
            }
            try (var otra = conexion.prepareStatement(
                    """
                    INSERT INTO cumplimiento.beneficiario_final
                      (id, usuario_id, nombre, documento, porcentaje_participacion, tipo_control, registrado_en)
                    VALUES (gen_random_uuid(), ?, 'Segunda', '0000022', 0, 'PARTICIPACION_ACCIONARIA', clock_timestamp())
                    """)) {
                otra.setObject(1, persona.usuarioId());
                otra.execute();
            }
            conexion.commit();
            try {
                enCurso.get(60, TimeUnit.SECONDS);
                falla = null;
            } catch (java.util.concurrent.ExecutionException e) {
                falla = e.getCause();
            }
        }

        assertThat(falla).isNull();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(2);
        assertThat(fotos(persona.usuarioId())).isEqualTo("1/3");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT nombre FROM cumplimiento.beneficiario_final WHERE usuario_id = ? AND sustituido_en IS NULL",
                                persona.usuarioId())
                        .get(0, String.class))
                .isEqualTo("Tercera");
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-13 · con svc_cumplimiento, dos re-declaraciones simultaneas (x20): ninguna falla, ninguna se pierde, queda una sola foto vigente")
    void dosRedeclaracionesSimultaneas() throws Exception {
        for (int i = 0; i < 20; i++) {
            ContextoSesion persona = contexto();
            comoServicio(() -> pepCU.ejecutar(conUnBeneficiario(persona.usuarioId(), "Primera"), persona));
            var una = conUnBeneficiario(persona.usuarioId(), "Una");
            var otra = conUnBeneficiario(persona.usuarioId(), "Otra");

            var fallas = aLaVez(
                    () -> comoServicio(() -> pepCU.ejecutar(una, persona)),
                    () -> comoServicio(() -> pepCU.ejecutar(otra, persona)));

            assertThat(fallas).as("repeticion %d", i).isEmpty();
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                            persona.usuarioId()))
                    .as("repeticion %d: ninguna declaracion se pierde", i)
                    .isEqualTo(3);
            assertThat(fotos(persona.usuarioId())).as("repeticion %d", i).isEqualTo("1/3");
        }
    }

    @Test
    @DisplayName(
            "rls: REV-6 R6-11 · con svc_cumplimiento, el analista eleva a REFORZADA a un PEP con una diligencia vieja COMPLETA de un revisor: sin 500, la vieja queda intacta")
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
