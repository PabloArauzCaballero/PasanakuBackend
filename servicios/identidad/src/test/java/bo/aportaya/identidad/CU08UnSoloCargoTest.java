package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** Decision del duenio (2026-12-30): en produccion una cuenta del personal tiene un solo cargo (AP-CU08-25). */
class CU08UnSoloCargoTest extends BaseDeDosPersonas {

    private static final String YA_TIENE = "AP-CU08-25";

    private static final AccesosRepositorio EN_PRODUCCION = new AccesosRepositorio(true);

    private static UUID cargo() {
        return fixtura.rolGlobal("CARGO_" + SufijoUnico.nuevo());
    }

    /** La unica escritura, con la sesion de quien otorga (la que le abre su caso de uso). */
    private static void dar(AccesosRepositorio repositorio, UUID persona, UUID rol, UUID otorgante) {
        TransaccionesDePrueba.comoOperador(
                dsl,
                otorgante,
                sesion -> repositorio.asignar(
                        sesion,
                        persona,
                        rol,
                        "GLOBAL",
                        Optional.empty(),
                        otorgante,
                        Optional.empty(),
                        OffsetDateTime.now()));
    }

    @Test
    @DisplayName("Dado producción · Cuando se suma un segundo cargo · Entonces se rechaza; revocado el primero, entra")
    void unSoloCargo() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = operador();
            UUID quien = operador();
            UUID primero = cargo();
            UUID segundo = cargo();
            dar(EN_PRODUCCION, persona, rolLlamado("PARTICIPANTE"), quien);
            dar(EN_PRODUCCION, persona, primero, quien);

            rechaza(YA_TIENE, () -> dar(EN_PRODUCCION, persona, segundo, quien));
            assertThat(asignaciones(persona)).isEqualTo(2);

            semilla.execute(
                    """
                    UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'cambio de cargo'
                     WHERE usuario_id = ? AND rol_id = ?
                    """,
                    persona,
                    primero);
            dar(EN_PRODUCCION, persona, segundo, quien);
            assertThat(asignaciones(persona)).isEqualTo(2);
        });
    }

    @Test
    @DisplayName("Dado TEST o desarrollo · Cuando se suma un segundo cargo · Entonces se permite y se cuenta")
    void fueraDeProduccionSeSuman() throws IOException {
        String diagnostico = Files.readString(Path.of("../../despliegue/diagnosticos/cuentas_con_dos_cargos.sql"));
        enTransaccionQueSeDeshace(() -> {
            int antes = (Integer) columna(diagnostico);
            UUID persona = operador();
            UUID quien = operador();
            dar(accesos, persona, cargo(), quien);
            dar(accesos, persona, cargo(), quien);
            assertThat(asignaciones(persona)).isEqualTo(2);
            assertThat((Integer) columna(diagnostico)).isEqualTo(antes + 1);
        });
    }

    @Test
    @DisplayName("Dado una solicitud pendiente · Cuando la persona recibe otro cargo · Entonces aprobarla se rechaza")
    void alAprobar() {
        var enProduccion = new CU135GobernarRoles(
                new Datos(dsl),
                new RolesPersonalizadosRepositorio(),
                EN_PRODUCCION,
                DOBLE_DE_STEP_UP,
                Avisos.deIdentidad(),
                Reloj.delSistema());
        enTransaccionQueSeDeshace(() -> {
            UUID persona = operador();
            UUID solicitud = pedir(operador(), persona, rolDeRiesgo("ALTO"));
            dar(EN_PRODUCCION, persona, cargo(), operador());

            rechaza(YA_TIENE, () -> enProduccion.aprobar(solicitud, MOTIVO, EVIDENCIA, como(operador())));
        });
    }

    @Test
    @DisplayName("Dado dos asignaciones a la vez · Cuando corren en producción · Entonces queda un solo cargo")
    void dosALaVez() throws Exception {
        UUID persona = operador();
        UUID quien = operador();
        UUID uno = cargo();
        UUID otro = cargo();
        var primeraEscrita = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Future<?> primera = hilos.submit(() -> transaccion.execute(estado -> {
                dar(EN_PRODUCCION, persona, uno, quien);
                primeraEscrita.countDown();
                esperar(soltar);
                return null;
            }));
            esperar(primeraEscrita);
            Future<?> segunda = hilos.submit(() -> transaccion.execute(estado -> {
                dar(EN_PRODUCCION, persona, otro, quien);
                return null;
            }));
            esperarAQueQuedeFrenada(segunda);
            soltar.countDown();
            primera.get(30, TimeUnit.SECONDS);
            assertThatThrownBy(() -> segunda.get(30, TimeUnit.SECONDS)).hasCauseInstanceOf(ErrorDeNegocio.class);
            assertThat(asignaciones(persona)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Dado los perfiles activos · Cuando son solo local o test · Entonces se permite; si no, rige la regla")
    void elAmbienteSaleDeLosPerfiles() {
        for (String perfiles : new String[] {"local", "test", "local,test"}) {
            enTransaccionQueSeDeshace(() -> {
                var repositorio = conPerfiles(perfiles.split(","));
                UUID persona = operador();
                dar(repositorio, persona, cargo(), operador());
                dar(repositorio, persona, cargo(), operador());
                assertThat(asignaciones(persona)).as(perfiles).isEqualTo(2);
            });
        }
        for (String perfiles : new String[] {"", "production", "staging", "production,local"}) {
            enTransaccionQueSeDeshace(() -> {
                var repositorio = conPerfiles(perfiles.isEmpty() ? new String[0] : perfiles.split(","));
                UUID persona = operador();
                dar(repositorio, persona, cargo(), operador());
                UUID segundo = cargo();
                UUID quien = operador();
                rechaza(YA_TIENE, () -> dar(repositorio, persona, segundo, quien));
            });
        }
    }

    private static AccesosRepositorio conPerfiles(String... perfiles) {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        return new AccesosRepositorio(entorno);
    }

    /** Hasta que la segunda este parada en el candado: solo ahi la primera confirma. */
    private static void esperarAQueQuedeFrenada(Future<?> segunda) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while ((Integer) columna("SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")
                == 0) {
            if (segunda.isDone() || System.nanoTime() > limite) {
                throw new AssertionError("la segunda asignacion no quedo esperando a la primera");
            }
            Thread.onSpinWait();
        }
    }

    private static void esperar(CountDownLatch senal) {
        try {
            if (!senal.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("la otra transaccion no llego");
            }
        } catch (InterruptedException interrumpida) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrumpida);
        }
    }
}
