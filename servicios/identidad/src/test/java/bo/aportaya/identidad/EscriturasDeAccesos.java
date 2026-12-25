package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;

/**
 * Escribir accesos directo en la base, salteando el servicio, con el rol de produccion ({@code svc_identidad}). Cada escritura
 * va en su propia conexion: dentro de una sola transaccion no se veria una carrera.
 */
abstract class EscriturasDeAccesos extends BaseDeCU08 {

    protected UUID persona;
    protected UUID ejecuta;
    protected UUID autoriza;

    @BeforeEach
    void dosRolesIncompatibles() {
        persona = fixtura.usuario("+59176" + ThreadLocalRandom.current().nextInt(100_000, 1_000_000));
        ejecuta = rolCon("ENTREGA_EJECUTAR");
        autoriza = rolCon("ENTREGA_AUTORIZAR");
    }

    protected UUID rolCon(String permiso) {
        UUID rol = fixtura.rolGlobal("E13_" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.darPermisoAlRol(rol, fixtura.permisoDelCatalogo(permiso, "segregacion", "SEGREGAR"));
        return rol;
    }

    /** Una escritura directa, sobre la conexion que se le de. */
    protected interface Escritura {
        void en(DSLContext conexion);
    }

    protected Escritura asignacion(UUID rol) {
        return asignacion(rol, null);
    }

    protected Escritura asignacion(UUID rol, OffsetDateTime vigenteHasta) {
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

    protected static Escritura permisoAlRol(UUID rol, String permiso) {
        return conexion -> conexion.execute(
                "INSERT INTO identidad.rol_permiso (rol_id, permiso_id) SELECT ?, id FROM identidad.permiso WHERE codigo = ?",
                rol,
                permiso);
    }

    /** Las dos escrituras a la vez, cada una en su conexion: cuantas entraron. */
    protected static int aLaVez(ExecutorService hilos, Escritura una, Escritura otra) throws Exception {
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

    protected int vivas() {
        return dsl.fetchCount(
                DSL.table("identidad.asignacion_rol"),
                org.jooq
                        .impl
                        .DSL
                        .field("usuario_id")
                        .eq(persona)
                        .and(DSL.field("revocada_en").isNull()));
    }

    protected static void comoServicio(Escritura escritura) throws SQLException {
        ejecutar("sistema", escritura);
    }

    protected static void ejecutar(String rolDeContexto, Escritura escritura) throws SQLException {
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
