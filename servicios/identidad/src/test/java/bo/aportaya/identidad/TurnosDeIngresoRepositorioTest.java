package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.dominio.TurnosDeCalculo.Quien;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Condicion 171 · el ingreso con todos los turnos de calculo ocupados, con la aplicacion y la base reales. */
@TestPropertySource(
        properties = {
            "aportaya.acceso.turnos.simultaneos=2",
            "aportaya.acceso.turnos.reservados-para-servicios=1",
            "aportaya.acceso.turnos.espera=PT1S"
        })
class TurnosDeIngresoRepositorioTest extends BaseDeCorreoDelAlta {

    @Autowired
    private CU04Autenticar ingreso;

    @Autowired
    private TurnosDeCalculo turnos;

    @Autowired
    private HikariDataSource fuente;

    private final ExecutorService hilos = Executors.newCachedThreadPool();
    private final CountDownLatch soltar = new CountDownLatch(1);
    private String telefono;

    @BeforeEach
    void unaPersona() {
        telefono = TelefonosDePrueba.unico();
        new FixturaDeIdentidad(dsl).usuario(telefono);
    }

    @AfterEach
    void soltarTodo() {
        soltar.countDown();
        hilos.shutdownNow();
        dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE telefono_e164 = ?", telefono);
    }

    private void ocuparElComun() throws InterruptedException {
        CountDownLatch dentro = new CountDownLatch(1);
        hilos.submit(() -> turnos.con(Quien.PERSONA, 1, () -> {
            dentro.countDown();
            try {
                soltar.await();
            } catch (InterruptedException fin) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        dentro.await();
    }

    private String entrar(String quien) {
        return ingreso.ejecutar(
                        new EntradaAutenticacion(
                                quien,
                                "una-clave-equivocada".toCharArray(),
                                "huella-de-prueba",
                                "ANDROID",
                                "127.0.0.1",
                                "prueba",
                                UUID.randomUUID().toString(),
                                Optional.empty(),
                                false,
                                Duration.ofHours(8)),
                        new PoliticaDeIntentos(5, Duration.ofMinutes(30)))
                .codigo()
                .orElseThrow()
                .valor();
    }

    private int cuantos(String sql, Object... valores) {
        return ((Number) dsl.fetchValue(sql, valores)).intValue();
    }

    @Test
    @DisplayName(
            "rechaza · sin turno el ingreso pide probar de nuevo, no cuenta como intento, no bloquea y no espera con una conexion tomada")
    void sinTurnoNoCuenta() throws Exception {
        assertThat(entrar(telefono)).isEqualTo("AP-CU04-01");
        int intentos = cuantos("SELECT count(*) FROM identidad.intento_autenticacion");
        ocuparElComun();

        var esperando = hilos.submit(() -> entrar(telefono));
        // Lo unico que mira antes de esperar es si la cuenta es de un servicio: esa consulta termina enseguida.
        Thread.sleep(300);
        int tomadas = 0;
        while (!esperando.isDone()) {
            tomadas = Math.max(tomadas, fuente.getHikariPoolMXBean().getActiveConnections());
            Thread.sleep(100);
        }
        assertThat(tomadas).as("conexiones durante la espera").isZero();
        assertThatThrownBy(esperando::get).hasCauseInstanceOf(ServicioNoDisponible.class);
        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> entrar(telefono)).isInstanceOf(ServicioNoDisponible.class);
            assertThatThrownBy(() -> entrar(TelefonosDePrueba.unico())).isInstanceOf(ServicioNoDisponible.class);
        }
        assertThat(cuantos("SELECT count(*) FROM identidad.intento_autenticacion"))
                .isEqualTo(intentos);
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.bloqueo_cuenta b JOIN identidad.usuario u ON u.id = b.usuario_id WHERE u.telefono_e164 = ?",
                        telefono))
                .isZero();
        soltar.countDown();
        assertThat(entrar(telefono)).isEqualTo("AP-CU04-01");
    }

    @Test
    @DisplayName("limite · con las personas ocupando todo, una cuenta de servicio si llega a que le miren la clave")
    void elServicioEntra() throws Exception {
        String deServicio = TelefonosDePrueba.unico();
        var fixtura = new FixturaDeIdentidad(dsl);
        UUID cuenta = fixtura.usuario(deServicio);
        UUID rol = dsl.fetchOptional("SELECT id FROM identidad.rol WHERE codigo LIKE 'SERVICIO\\_%' LIMIT 1")
                .map(f -> f.get(0, UUID.class))
                .orElseGet(() -> fixtura.rolGlobal("SERVICIO_PRUEBA"));
        fixtura.asignarRol(cuenta, rol);
        ocuparElComun();
        assertThat(entrar(deServicio)).isEqualTo("AP-CU04-01");
        assertThatThrownBy(() -> entrar(telefono)).isInstanceOf(ServicioNoDisponible.class);
        dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", cuenta);
    }
}
