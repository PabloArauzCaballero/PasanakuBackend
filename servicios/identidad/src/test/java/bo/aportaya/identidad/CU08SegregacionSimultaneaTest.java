package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-SEG-21 · con dos cambios a la vez entra uno solo: dos asignaciones, asignar y editar el rol, o dos administradores. */
class CU08SegregacionSimultaneaTest extends EscriturasDeAccesos {

    @Test
    @DisplayName(
            "Dadas dos asignaciones incompatibles a la vez · Cuando las dos escriben · Entonces queda una sola, en cada ronda")
    void dosAsignacionesALaVez() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 10; ronda++) {
                dosRolesIncompatibles();
                assertThat(aLaVez(hilos, asignacion(ejecuta), asignacion(autoriza)))
                        .as("ronda %s", ronda)
                        .isEqualTo(1);
                assertThat(vivas()).as("ronda %s", ronda).isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "Dado un rol inofensivo · Cuando a la vez se lo asigna y se le suma el permiso contrario · Entonces entra uno solo de los dos cambios")
    void asignarElRolMientrasSeLoEdita() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 10; ronda++) {
                dosRolesIncompatibles();
                UUID vacio =
                        fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
                comoServicio(asignacion(ejecuta));
                assertThat(aLaVez(hilos, asignacion(vacio), permisoAlRol(vacio, "ENTREGA_AUTORIZAR")))
                        .as("ronda %s", ronda)
                        .isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "Dados dos administradores a la vez · Cuando asignan por el servicio dos roles incompatibles · Entonces uno recibe AP-CU08-03 y no una falla interna")
    void dosAdministradoresALaVez() throws Exception {
        UUID administrador = fixtura.otorgante();
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 10; ronda++) {
                dosRolesIncompatibles();
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<String>> intentos = new ArrayList<>();
                for (UUID rol : List.of(ejecuta, autoriza)) {
                    var entrada = new EntradaAsignacion(
                            persona,
                            rol,
                            "GLOBAL",
                            Optional.empty(),
                            Optional.empty(),
                            "Cobertura de funciones aprobada");
                    intentos.add(hilos.submit(() -> {
                        largada.await();
                        try {
                            transaccion.execute(e -> asignar.ejecutar(entrada, comoAdministrador(administrador)));
                            return "asignado";
                        } catch (ErrorDeNegocio rechazo) {
                            return rechazo.codigo().toString();
                        }
                    }));
                }
                largada.countDown();
                List<String> resultados = new ArrayList<>();
                for (Future<String> intento : intentos) {
                    resultados.add(intento.get(30, TimeUnit.SECONDS));
                }
                assertThat(resultados).as("ronda %s", ronda).containsExactlyInAnyOrder("asignado", "AP-CU08-03");
                assertThat(vivas()).as("ronda %s", ronda).isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }
}
