package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-135 · quitarle un permiso a un rol no deja viva la sesion de quien esta entrando, ni la de quien recien recibe el rol. */
class CU135QuitarPermisoEnSerieTest extends BaseDeGobiernoCU08 {

    private static CU135GobernarRoles casoDeUso;

    private UUID actor;
    private UUID rol;
    private String queda;
    private String sale;

    @BeforeAll
    static void armarElCaso() {
        casoDeUso = new CU135GobernarRoles(
                new Datos(dsl),
                new RolesPersonalizadosRepositorio(),
                accesos,
                DOBLE_DE_STEP_UP,
                Avisos.deIdentidad(),
                Reloj.delSistema());
    }

    @BeforeEach
    void unRolConDosPermisos() {
        actor = operador();
        queda = permisoBajo();
        sale = permisoBajo();
        rol = fixtura.rolGlobal("SERIE_" + sufijo());
        semilla.execute("UPDATE identidad.rol SET es_sistema = false WHERE id = ?", rol);
        for (String codigo : List.of(queda, sale)) {
            fixtura.darPermisoAlRol(
                    rol,
                    semilla.fetchOne("SELECT id FROM identidad.permiso WHERE codigo = ?", codigo)
                            .get(0, UUID.class));
        }
    }

    @Test
    @DisplayName(
            "concurrencia: quitar un permiso espera al ingreso a medio terminar de un titular y tambien cierra su sesion")
    void conUnIngresoEnCurso() throws Exception {
        UUID titular = personaConFactor();
        fixtura.asignarRol(titular, rol, actor);

        mientras(() -> {
            CandadoDePersona.tomar(dsl, titular);
            abrirSesion(titular);
        });

        assertThat(sesionesVivas(titular)).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: quitar un permiso espera a la asignacion en curso, y a esa persona tambien le cierra la sesion")
    void conUnaAsignacionEnCurso() throws Exception {
        UUID nueva = personaConFactor();
        UUID ajena = personaConFactor();
        abrirSesion(nueva);
        abrirSesion(ajena);

        mientras(() -> recibeElRol(nueva));

        assertThat(sesionesVivas(nueva)).isZero();
        assertThat(sesionesVivas(ajena))
                .as("a quien no tiene el rol no se la corta")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos ediciones a la vez del mismo rol con varios titulares terminan las dos")
    void dosEdicionesNoSeTraban() throws Exception {
        List<UUID> titulares = List.of(personaConFactor(), personaConFactor(), personaConFactor());
        titulares.forEach(t -> {
            fixtura.asignarRol(t, rol, actor);
            abrirSesion(t);
        });
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Future<?> una = hilos.submit(this::quitar);
            Future<?> otra = hilos.submit(this::quitar);
            una.get(30, TimeUnit.SECONDS);
            otra.get(30, TimeUnit.SECONDS);
        }
        assertThat(titulares).allSatisfy(t -> assertThat(sesionesVivas(t)).isZero());
    }

    @Test
    @DisplayName(
            "concurrencia: quien suma un permiso y quien quita otro, a la vez y sobre el mismo rol, terminan los dos")
    void sumarYQuitarNoSeTraban() throws Exception {
        UUID titular = personaConFactor();
        fixtura.asignarRol(titular, rol, actor);
        abrirSesion(titular);
        String entra = permisoBajo();
        var tomado = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(3)) {
            // Con el candado del catalogo tomado por otro, la que quita espera primero y la que suma despues.
            Future<?> otro = hilos.submit(() -> transaccion.executeWithoutResult(t -> {
                new RolesPersonalizadosRepositorio().esperarAsignacionesEnCurso(dsl);
                tomado.countDown();
                esperar(soltar);
            }));
            assertThat(tomado.await(30, TimeUnit.SECONDS)).isTrue();
            Future<?> quita = hilos.submit(this::quitar);
            hastaQueEsperen(1);
            Future<?> suma = hilos.submit(() -> editar(permisosDelRolMas(entra)));
            hastaQueEsperen(2);
            soltar.countDown();
            otro.get(30, TimeUnit.SECONDS);
            quita.get(30, TimeUnit.SECONDS);
            suma.get(30, TimeUnit.SECONDS);
        }
        assertThat(sesionesVivas(titular)).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: retirar un rol espera a la asignacion en curso y se niega, porque alguien lo acaba de recibir")
    void retirarConUnaAsignacionEnCurso() throws Exception {
        UUID nueva = personaConFactor();

        assertThatThrownBy(() -> mientras(
                        () -> recibeElRol(nueva),
                        () -> transaccion.executeWithoutResult(
                                t -> casoDeUso.retirar(rol, "Ya no se usa", EVIDENCIA, como(actor)))))
                .rootCause()
                .hasMessageContaining("Revoca primero las asignaciones vigentes");
    }

    @Test
    @DisplayName("concurrencia: asignar un rol espera a quien lo esta retirando y se niega, sin dejar la asignacion")
    void asignarMientrasSeRetira() {
        UUID destinatario = operador();

        assertThatThrownBy(() -> mientras(
                        () -> casoDeUso.retirar(rol, "Ya no se usa", EVIDENCIA, como(actor)),
                        () -> transaccion.executeWithoutResult(t -> asignar(operador(), destinatario, rol))))
                .rootCause()
                .hasMessageContaining("Ese rol no existe");
        assertThat(semilla.fetchCount(semilla.selectOne()
                        .from("identidad.asignacion_rol")
                        .where("usuario_id = ? AND rol_id = ?", destinatario, rol)))
                .isZero();
    }

    /** Lo primero queda hecho y sin confirmar; la edicion empieza y espera; recien ahi se confirma. */
    private void mientras(Runnable loPrimero) throws Exception {
        mientras(loPrimero, this::quitar);
    }

    private void mientras(Runnable loPrimero, Runnable loSegundo) throws Exception {
        var hecho = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Future<?> primero = hilos.submit(() -> transaccion.executeWithoutResult(t -> {
                loPrimero.run();
                hecho.countDown();
                esperar(confirmar);
            }));
            assertThat(hecho.await(30, TimeUnit.SECONDS)).isTrue();
            Future<?> edicion = hilos.submit(loSegundo);
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!edicion.isDone() && !alguienEspera() && System.nanoTime() < limite) {
                Thread.onSpinWait();
            }
            assertThat(edicion.isDone()).as("espera a lo que esta en curso").isFalse();
            confirmar.countDown();
            primero.get(30, TimeUnit.SECONDS);
            edicion.get(30, TimeUnit.SECONDS);
        }
    }

    private void quitar() {
        editar(Set.of(queda));
    }

    private void editar(Set<String> permisos) {
        transaccion.executeWithoutResult(t -> casoDeUso.editar(
                rol,
                new PedidoDeEdicion("Rol de prueba", "x", permisos, "Cambio de funciones", EVIDENCIA),
                como(actor)));
    }

    private Set<String> permisosDelRolMas(String otro) {
        return Set.of(queda, sale, otro);
    }

    private static void esperar(CountDownLatch senal) {
        try {
            senal.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean alguienEspera() {
        return cuantosEsperan() > 0;
    }

    private static int cuantosEsperan() {
        return semilla.fetchCount(semilla.selectOne().from("pg_locks").where("locktype = 'advisory' AND NOT granted"));
    }

    private static void hastaQueEsperen(int cuantos) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (cuantosEsperan() < cuantos && System.nanoTime() < limite) {
            Thread.onSpinWait();
        }
        assertThat(cuantosEsperan()).isEqualTo(cuantos);
    }

    private void recibeElRol(UUID persona) {
        dsl.execute(
                """
                INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                VALUES (?, ?, 'GLOBAL', ?, now())
                """,
                persona,
                rol,
                actor);
    }

    private static UUID personaConFactor() {
        UUID persona = fixtura.usuario(TelefonosDePrueba.unico());
        fixtura.factor(persona, "TOTP", true, true); // R-SEG-10
        return persona;
    }

    private static void abrirSesion(UUID persona) {
        fixtura.sesionAbierta(persona);
    }

    private static String permisoBajo() {
        String codigo = "SERIE_P_" + sufijo();
        fixtura.permiso(codigo, "tablero", "VER", false);
        return codigo;
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(java.util.Locale.ROOT);
    }
}
