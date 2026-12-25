package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-SEG-21 · la base rechaza que una persona reuna permisos incompatibles, con el rol de produccion ({@code svc_identidad})
 * y salteando el servicio. Cada escritura va en su propia conexion: dentro de una sola transaccion no se veria la carrera.
 */
class CU08SegregacionEnLaBaseTest extends BaseDeCU08 {

    private UUID persona;
    private UUID ejecuta;
    private UUID autoriza;

    @BeforeEach
    void dosRolesIncompatibles() {
        persona = fixtura.usuario("+59176" + ThreadLocalRandom.current().nextInt(100_000, 1_000_000));
        ejecuta = rolCon("ENTREGA_EJECUTAR");
        autoriza = rolCon("ENTREGA_AUTORIZAR");
    }

    @Test
    @DisplayName(
            "Dado quien ejecuta entregas · Cuando se le suma el rol que las autoriza · Entonces la base lo rechaza (R-SEG-21)")
    void segundoRolIncompatible() throws SQLException {
        comoServicio(asignacion(ejecuta));

        assertThatThrownBy(() -> comoServicio(asignacion(autoriza))).hasMessageContaining("R-SEG-21");
        assertThat(asignacionesDe(persona)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un rol que la persona ya tiene · Cuando se le suma al rol el permiso contrario, sin contexto de sesion · Entonces la base lo rechaza")
    void porElCaminoDelRol() throws SQLException {
        UUID vacio = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        comoServicio(asignacion(ejecuta));
        comoServicio(asignacion(vacio));

        assertThatThrownBy(() -> ejecutar("", permisoAlRol(vacio, "ENTREGA_AUTORIZAR")))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dado un rol con un permiso · Cuando se le suma el permiso contrario · Entonces la base lo rechaza aunque nadie lo tenga")
    void elRolSolo() {
        assertThatThrownBy(() -> comoServicio(permisoAlRol(ejecuta, "ENTREGA_AUTORIZAR")))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dada una asignacion vencida · Cuando se le alarga la vigencia y completa un par · Entonces la base lo rechaza")
    void alargarUnaVencida() throws SQLException {
        comoServicio(asignacion(ejecuta));
        comoServicio(asignacion(autoriza, OffsetDateTime.now().minusMinutes(1)));

        assertThatThrownBy(() -> comoServicio(c -> c.execute(
                        "UPDATE identidad.asignacion_rol SET vigente_hasta = NULL WHERE usuario_id = ? AND rol_id = ?",
                        persona,
                        autoriza)))
                .hasMessageContaining("R-SEG-21");
    }

    @Test
    @DisplayName(
            "Dado quien ya estaba en conflicto · Cuando se le revoca un rol · Entonces se puede: quitar acceso nunca se rechaza")
    void revocarSiempreSePuede() throws SQLException {
        comoServicio(asignacion(ejecuta));
        // El conflicto anterior a la regla: solo el dueno de la base puede fabricarlo, apagando el disparador.
        transaccion.executeWithoutResult(estado -> {
            dsl.execute("SET LOCAL session_replication_role = 'replica'");
            asignacion(autoriza).en(dsl);
        });
        assertThat(vivas()).isEqualTo(2);

        comoServicio(c -> c.execute(
                """
                UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'regularizacion'
                 WHERE usuario_id = ? AND rol_id = ?
                """,
                persona,
                autoriza));

        assertThat(vivas()).isEqualTo(1);
    }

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

    private UUID rolCon(String permiso) {
        UUID rol = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.darPermisoAlRol(rol, fixtura.permisoDelCatalogo(permiso, "segregacion", "SEGREGAR"));
        return rol;
    }

    /** Una escritura directa, sobre la conexion que se le de. */
    private interface Escritura {
        void en(DSLContext conexion);
    }

    private Escritura asignacion(UUID rol) {
        return asignacion(rol, null);
    }

    private Escritura asignacion(UUID rol, OffsetDateTime vigenteHasta) {
        UUID destinatario = persona;
        UUID otorgante = fixtura.otorgante();
        return conexion -> conexion.execute(
                """
                INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en, vigente_hasta)
                VALUES (?, ?, 'GLOBAL', ?, now() - interval '1 hour', ?::timestamptz)
                """,
                destinatario,
                rol,
                otorgante,
                vigenteHasta);
    }

    private static Escritura permisoAlRol(UUID rol, String permiso) {
        return conexion -> conexion.execute(
                "INSERT INTO identidad.rol_permiso (rol_id, permiso_id) SELECT ?, id FROM identidad.permiso WHERE codigo = ?",
                rol,
                permiso);
    }

    /** Las dos escrituras a la vez, cada una en su conexion: cuantas entraron. */
    private static int aLaVez(ExecutorService hilos, Escritura una, Escritura otra) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> intentos = new ArrayList<>();
        for (Escritura escritura : List.of(una, otra)) {
            intentos.add(hilos.submit(() -> {
                largada.await();
                try {
                    comoServicio(escritura);
                    return true;
                } catch (DataAccessException rechazo) {
                    assertThat(rechazo.getMessage()).contains("R-SEG-21");
                    return false;
                }
            }));
        }
        largada.countDown();
        int entraron = 0;
        for (Future<Boolean> intento : intentos) {
            entraron += intento.get(30, TimeUnit.SECONDS) ? 1 : 0;
        }
        return entraron;
    }

    private int vivas() {
        return dsl.fetchCount(
                DSL.table("identidad.asignacion_rol"),
                org.jooq
                        .impl
                        .DSL
                        .field("usuario_id")
                        .eq(persona)
                        .and(DSL.field("revocada_en").isNull()));
    }

    private static void comoServicio(Escritura escritura) throws SQLException {
        ejecutar("sistema", escritura);
    }

    private static void ejecutar(String rolDeContexto, Escritura escritura) throws SQLException {
        var c = BaseDePrueba.contenedor();
        try (Connection conexion = DriverManager.getConnection(c.getJdbcUrl(), c.getUsername(), c.getPassword())) {
            conexion.setAutoCommit(false);
            DSLContext propia = DSL.using(conexion, SQLDialect.POSTGRES);
            propia.execute("SET LOCAL ROLE svc_identidad");
            propia.execute("SELECT set_config('app.rol', ?, true)", rolDeContexto);
            escritura.en(propia);
            conexion.commit();
        }
    }
}
