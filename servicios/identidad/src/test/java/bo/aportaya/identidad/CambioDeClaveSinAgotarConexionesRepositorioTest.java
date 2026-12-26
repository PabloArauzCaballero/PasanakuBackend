package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU09PedirClaveOlvidada;
import bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-09 §1 · con la aplicacion, el pool y los turnos de produccion: inundar una cuenta no deja sin conexiones a las demas. */
@TestPropertySource(
        properties = {
            "spring.datasource.hikari.maximum-pool-size=20",
            "aportaya.acceso.turnos.simultaneos=4",
            "aportaya.acceso.turnos.reservados-para-servicios=1"
        })
class CambioDeClaveSinAgotarConexionesRepositorioTest extends BaseDeCorreoDelAlta {

    private static final String CLAVE = "clave-sintetica-actual-1";
    private static final int A_LA_VEZ = 40;

    @Autowired
    private CambiarClaveDeCuenta cambio;

    @Autowired
    private CU04Autenticar ingreso;

    @Autowired
    private CU09PedirClaveOlvidada olvidada;

    @Autowired
    private HasheadorDeCredencial hasheador;

    @Autowired
    private HikariDataSource fuente;

    @Autowired
    private PlatformTransactionManager gestor;

    private final ExecutorService hilos = Executors.newCachedThreadPool();
    private final List<UUID> creadas = new ArrayList<>();
    private String conocida;
    private String telefonoDeOtra;

    private record Persona(UUID id, String telefono) {}

    @BeforeEach
    void otraPersona() {
        BaseDeClaveOlvidada.sembrarPolitica(dsl);
        conocida = "huella-" + UUID.randomUUID();
        telefonoDeOtra = persona(conocida).telefono();
    }

    @AfterEach
    void soltar() {
        hilos.shutdownNow();
        creadas.forEach(id -> dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", id));
    }

    private Persona persona(String huella) {
        var fixtura = new FixturaDeIdentidad(dsl);
        String telefono = TelefonosDePrueba.unico();
        UUID id = fixtura.usuario(telefono);
        creadas.add(id);
        fixtura.credencial(id, hasheador.hashear(CLAVE.toCharArray()));
        fixtura.dispositivoConfiable(id, huella);
        return new Persona(id, telefono);
    }

    private String cambiarMal(UUID quien) {
        try {
            cambio.cambiar(
                    "esta-no-es-" + UUID.randomUUID(),
                    "una-clave-nueva-1",
                    null,
                    ContextoSesion.de(quien, "PARTICIPANTE", traza()),
                    origen());
            return "OK";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        } catch (ServicioNoDisponible sinTurno) {
            return "SIN_TURNO";
        }
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private static InvitacionesDeCuenta.Origen origen() {
        return new InvitacionesDeCuenta.Origen("127.0.0.1", "prueba", traza());
    }

    private String laOtraIngresa() {
        try {
            return ingreso.ejecutar(
                            new EntradaAutenticacion(
                                    telefonoDeOtra,
                                    CLAVE.toCharArray(),
                                    conocida,
                                    "ANDROID",
                                    "127.0.0.1",
                                    "prueba",
                                    UUID.randomUUID().toString(),
                                    Optional.empty(),
                                    false,
                                    Duration.ofHours(8)),
                            new PoliticaDeIntentos(5, Duration.ofMinutes(30)))
                    .codigo()
                    .map(CodigoError::valor)
                    .orElse("ENTRA");
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        }
    }

    /** Lanza todo a la vez y, mientras tanto, la otra persona ingresa cinco veces. Devuelve lo que contestaron. */
    private List<String> mientrasLaOtraIngresa(List<Callable<String>> pedidos) throws Exception {
        var salida = new CountDownLatch(1);
        var tomadas = new AtomicInteger();
        List<Future<String>> futuros = new ArrayList<>();
        for (var pedido : pedidos) {
            futuros.add(hilos.submit(() -> {
                salida.await();
                return pedido.call();
            }));
        }
        var mira = hilos.submit(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                tomadas.accumulateAndGet(fuente.getHikariPoolMXBean().getActiveConnections(), Math::max);
                Thread.onSpinWait();
            }
        });
        salida.countDown();
        List<String> deLaOtra = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            long antes = System.nanoTime();
            deLaOtra.add(laOtraIngresa());
            assertThat(Duration.ofNanos(System.nanoTime() - antes))
                    .as("lo que tarda la otra persona")
                    .isLessThan(Duration.ofSeconds(5));
        }
        List<String> respuestas = new ArrayList<>();
        for (var f : futuros) {
            respuestas.add(f.get(20, TimeUnit.SECONDS));
        }
        mira.cancel(true);
        assertThat(deLaOtra).as("lo que le contestan a la otra persona").containsOnly("ENTRA");
        assertThat(tomadas.get()).as("conexiones tomadas a la vez").isLessThan(20);
        return respuestas;
    }

    @Test
    @DisplayName("concurrencia · cuarenta cambios a la vez de la misma cuenta: las demas ingresan y sobran conexiones")
    void laMismaCuenta() throws Exception {
        UUID ana = persona("x").id();
        List<Callable<String>> pedidos = new ArrayList<>();
        for (int i = 0; i < A_LA_VEZ; i++) {
            pedidos.add(() -> cambiarMal(ana));
        }
        assertThat(mientrasLaOtraIngresa(pedidos))
                .filteredOn("AP-CU09-01"::equals)
                .hasSize(5);
    }

    @Test
    @DisplayName("concurrencia · cuarenta personas distintas fallan a la vez: las demas ingresan y sobran conexiones")
    void cuentasDistintas() throws Exception {
        List<Callable<String>> pedidos = new ArrayList<>();
        for (int i = 0; i < A_LA_VEZ; i++) {
            UUID quien = persona("x" + i).id();
            pedidos.add(() -> cambiarMal(quien));
        }
        assertThat(mientrasLaOtraIngresa(pedidos))
                .isSubsetOf("AP-CU09-01", "SIN_TURNO")
                .contains("AP-CU09-01");
    }

    private String olvide(String telefono) {
        try {
            olvidada.solicitar(new CU09PedirClaveOlvidada.Pedido(UUID.randomUUID(), telefono, "x"), origen());
            return "PEDIDO";
        } catch (ServicioNoDisponible sinLugar) {
            return "SIN_LUGAR";
        }
    }

    @Test
    @DisplayName(
            "concurrencia · cinco cambios equivocados y cuarenta olvidos de la misma cuenta: nada vence ni se rechaza")
    void conClaveOlvidada() throws Exception {
        Persona ana = persona("x");
        List<Callable<String>> pedidos = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            pedidos.add(() -> cambiarMal(ana.id()));
        }
        for (int i = 0; i < A_LA_VEZ; i++) {
            pedidos.add(() -> olvide(ana.telefono()));
        }
        var respuestas = mientrasLaOtraIngresa(pedidos);
        assertThat(respuestas).filteredOn("AP-CU09-01"::equals).hasSize(5);
        assertThat(respuestas).filteredOn("PEDIDO"::equals).hasSize(A_LA_VEZ);
    }

    @Test
    @DisplayName("concurrencia · cuarenta olvidos, de una cuenta y de cuarenta, no ocupan los turnos de quien ingresa")
    void soloOlvidos() throws Exception {
        String una = persona("x").telefono();
        List<Callable<String>> deUna = new ArrayList<>();
        List<Callable<String>> deMuchas = new ArrayList<>();
        for (int i = 0; i < A_LA_VEZ; i++) {
            String otra = persona("x").telefono();
            deUna.add(() -> olvide(una));
            deMuchas.add(() -> olvide(otra));
        }
        assertThat(mientrasLaOtraIngresa(deUna)).containsOnly("PEDIDO");
        assertThat(mientrasLaOtraIngresa(deMuchas)).containsOnly("PEDIDO");
    }

    @Test
    @DisplayName("rechaza · sin lugar para pedir, contesta lo mismo exista o no la cuenta, y el ingreso ajeno sigue")
    void sinLugarNoDiceNada() throws Exception {
        Persona ana = persona("x");
        String existe = persona("x").telefono();
        var tomado = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        hilos.submit(() -> new TransactionTemplate(gestor).executeWithoutResult(t -> {
            CandadoDePersona.tomar(dsl, ana.id());
            tomado.countDown();
            try {
                soltar.await();
            } catch (InterruptedException fin) {
                Thread.currentThread().interrupt();
            }
        }));
        tomado.await();
        try {
            for (int i = 0; i < 3; i++) {
                hilos.submit(() -> olvide(ana.telefono()));
            }
            Thread.sleep(500);
            var conCuenta = hilos.submit(() -> olvide(existe));
            var sinCuenta = hilos.submit(() -> olvide(TelefonosDePrueba.unico()));
            assertThat(laOtraIngresa()).isEqualTo("ENTRA");
            assertThat(conCuenta.get(10, TimeUnit.SECONDS)).isEqualTo("SIN_LUGAR");
            assertThat(sinCuenta.get(10, TimeUnit.SECONDS)).isEqualTo("SIN_LUGAR");
        } finally {
            soltar.countDown();
        }
    }
}
