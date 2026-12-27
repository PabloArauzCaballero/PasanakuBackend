package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09, CU-08 y CU-134 · quien cierra las sesiones de una persona espera al ingreso que ya empezo, y tambien cierra la suya. */
class CU09CierreDeSesionesEnSerieTest extends BaseDeCuentaDeOperador {

    private static final String NUEVA = "la-clave-nueva-del-operador-21";

    private UUID operador() {
        UUID id = operadorConClaveInutilizable(TelefonosDePrueba.unico());
        fixtura.factor(id, "TOTP", true, true); // R-SEG-10: sin el no abre sesion
        return id;
    }

    /** Un ingreso a medio terminar: tomo su turno y abrio la sesion, pero todavia no confirmo. */
    private void conUnIngresoSinTerminar(UUID usuario, Runnable cierre) throws Exception {
        var abierta = new CountDownLatch(1);
        var terminar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Future<?> ingreso = hilos.submit(() -> transaccion.executeWithoutResult(t -> {
                new AccesoRepositorio().serializarPorUsuario(dsl, usuario);
                fixtura.sesionAbierta(usuario);
                abierta.countDown();
                esperar(terminar);
            }));
            assertThat(abierta.await(30, TimeUnit.SECONDS)).isTrue();
            Future<?> cierra = hilos.submit(cierre);
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!cierra.isDone() && !alguienEsperaUnCandado() && System.nanoTime() < limite) {
                Thread.onSpinWait();
            }
            terminar.countDown();
            ingreso.get(30, TimeUnit.SECONDS);
            cierra.get(30, TimeUnit.SECONDS);
        }
        assertThat(sesionesVivasDe(usuario)).isZero();
    }

    private static boolean alguienEsperaUnCandado() {
        return siembra.fetchExists(siembra.selectOne().from("pg_locks").where("locktype = 'advisory' AND NOT granted"));
    }

    private static void esperar(CountDownLatch senal) {
        try {
            senal.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("concurrencia: la clave nueva por enlace no deja viva la sesion de un ingreso que se cruza")
    void porEnlace() throws Exception {
        UUID operador = operador();
        emitir(operador, AlcanceDeCuenta.CLAVE);
        String token = correo.ultimoToken();
        conUnIngresoSinTerminar(operador, () -> assertThat(
                        completar(token, NUEVA, null, null, null).exito())
                .isTrue());
    }

    @Test
    @DisplayName("concurrencia: retirar un rol, suspender o una medida tampoco dejan viva la sesion que se cruza")
    void porRetiroDeAcceso() throws Exception {
        UUID operador = operador();
        conUnIngresoSinTerminar(
                operador,
                () -> transaccion.executeWithoutResult(
                        t -> TransaccionesDePrueba.comoOperador(dsl, operador, c -> new AccesosRepositorio()
                                .cerrarSesionesDe(c, operador, "prueba", OffsetDateTime.now()))));
    }

    @Test
    @DisplayName("concurrencia: ningun cierre que acompana a una clave deja viva la sesion que se cruza")
    void porCambioDeCredencial() throws Exception {
        UUID operador = operador();
        conUnIngresoSinTerminar(
                operador,
                () -> transaccion.executeWithoutResult(
                        t -> TransaccionesDePrueba.comoOperador(dsl, operador, c -> new CredencialRepositorio()
                                .cerrarSesiones(c, operador, Optional.empty(), "prueba", OffsetDateTime.now()))));
    }

    @Test
    @DisplayName("rechaza por enlace la clave que ya tenia, y el enlace sigue sirviendo para elegir otra")
    void laVigentePorEnlace() {
        UUID operador = operador();
        emitir(operador, AlcanceDeCuenta.CLAVE);
        assertThat(completar(correo.ultimoToken(), NUEVA, null, null, null).exito())
                .isTrue();
        emitir(operador, AlcanceDeCuenta.CLAVE);
        String token = correo.ultimoToken();
        var misma = completar(token, NUEVA, null, null, null);
        assertThat(misma.rechazo().codigo().valor()).isEqualTo("AP-CU09-03");
        assertThat(completar(token, NUEVA + "-otra", null, null, null).exito()).isTrue();
    }
}
