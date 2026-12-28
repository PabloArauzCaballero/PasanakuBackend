package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-175 y CU-145 · quien edita un paquete y quien cambia un acceso toman los vinculos del negocio en el mismo orden, por id:
 * con ordenes distintos se traban entre si. PostgreSQL real: se retiene el primero y se mira que quedo tomado.
 */
class CU175VinculosEnOrdenTest extends BaseDeSocios {

    private static final String VINCULO =
            "SELECT 1 FROM publicidad.representante_socio_comercial WHERE id = ? FOR UPDATE NOWAIT";
    private static final String ASIGNACION =
            "SELECT 1 FROM publicidad.paquete_asignado_socio WHERE id = ? FOR UPDATE NOWAIT";

    private UUID socio;
    private UUID admin;
    private UUID atiende;
    private PaqueteDeSocio paquete;

    @BeforeEach
    void armar() {
        socio = socioActivoConProducto();
        admin = vinculado(socio, "ADMIN");
        atiende = vinculado(socio, "ATENCION");
        // Quien atiende tiene el id menor, y su fila es la ultima escrita: por orden de tabla iria segunda.
        if (contar("SELECT count(*) FROM (SELECT ?::uuid < ?::uuid AS antes) x WHERE antes", idDe(admin), idDe(atiende))
                == 1) {
            UUID otro = admin;
            admin = atiende;
            atiende = otro;
        }
        fijarRol(admin, "ADMIN");
        fijarRol(atiende, "ATENCION");
        paquete = cu175.crear(
                CU175QuienAtiendeAlCambiarElPaqueteTest.paquete(
                        null, "ORDEN_" + SECUENCIA.incrementAndGet(), true, null),
                UUID.randomUUID().toString(),
                sesionDe(usuario()));
        habilitar(paquete.id());
        // Ya avisados: el trabajo de difusion de un contexto de arranque sigue vivo en esta JVM y toma los pendientes.
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET version_difundida = coalesce(version, 0) WHERE socio_comercial_id = ?",
                socio);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?
                           AND (version_difundida IS NULL OR version_difundida < coalesce(version, 0))
                        """,
                        socio))
                .as("sin nada por difundir")
                .isZero();
    }

    private static void fijarRol(UUID usuario, String rol) {
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET rol = ? WHERE usuario_id = ?", rol, usuario);
    }

    private static UUID idDe(UUID usuario) {
        return UUID.fromString(
                uno("SELECT id::text FROM publicidad.representante_socio_comercial WHERE usuario_id = ?", usuario));
    }

    private void habilitar(UUID paqueteId) {
        cu175.habilitar(socio, paqueteId, "Prueba", UUID.randomUUID().toString(), sesionDe(usuario()));
    }

    private void correr(String operacion) {
        switch (operacion) {
            case "editar el paquete" ->
                cu175.editar(
                        CU175QuienAtiendeAlCambiarElPaqueteTest.paquete(paquete.id(), paquete.codigo(), false, paquete),
                        sesionDe(usuario()));
            case "habilitar otro paquete" ->
                habilitar(cu175.crear(
                                CU175QuienAtiendeAlCambiarElPaqueteTest.paquete(
                                        null, "ORDEN_" + SECUENCIA.incrementAndGet(), false, null),
                                UUID.randomUUID().toString(),
                                sesionDe(usuario()))
                        .id());
            case "cambiar el acceso" -> {
                int version = contar(
                        "SELECT coalesce(version, 0) FROM publicidad.representante_socio_comercial WHERE id = ?",
                        idDe(atiende));
                cambios.editar(socio, idDe(atiende), rol("VENTAS"), version, portal(admin), false);
            }
            case "quitar el acceso" ->
                cambios.revocar(socio, idDe(atiende), UUID.randomUUID().toString(), portal(admin), false);
            default -> throw new IllegalArgumentException(operacion);
        }
    }

    /** Con el primer vinculo retenido, espera a que la operacion quede frenada por el, mira, y la deja terminar. */
    private void frenada(String operacion, Runnable mirar) throws Exception {
        CompletableFuture<Void> curso;
        try (Connection retiene = BaseDePrueba.conexion()) {
            retiene.setAutoCommit(false);
            tomar(retiene, VINCULO, idDe(atiende));
            int pid;
            try (var s = retiene.createStatement();
                    var r = s.executeQuery("SELECT pg_backend_pid()")) {
                r.next();
                pid = r.getInt(1);
            }
            curso = CompletableFuture.runAsync(() -> correr(operacion));
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (contar("SELECT count(*) FROM pg_stat_activity WHERE ? = ANY (pg_blocking_pids(pid))", pid) == 0) {
                assertThat(curso.isDone())
                        .as("termino sin esperar al vinculo retenido")
                        .isFalse();
                assertThat(System.nanoTime()).as("nunca quedo esperando").isLessThan(limite);
                Thread.onSpinWait();
            }
            mirar.run();
            retiene.rollback();
        }
        curso.get(20, TimeUnit.SECONDS);
    }

    private static void tomar(Connection c, String consulta, UUID id) throws SQLException {
        try (var s = c.prepareStatement(consulta)) {
            s.setObject(1, id);
            assertThat(s.executeQuery().next()).isTrue();
        }
    }

    private static void probar(String consulta, UUID id) throws SQLException {
        try (Connection otra = BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            tomar(otra, consulta, id);
            otra.rollback();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"editar el paquete", "habilitar otro paquete", "cambiar el acceso", "quitar el acceso"})
    @DisplayName("concurrencia: todos toman los vinculos por id; quien espera al primero no tiene tomado el siguiente")
    void mismoOrden(String operacion) throws Exception {
        frenada(operacion, () -> assertThatCode(() -> probar(VINCULO, idDe(admin)))
                .doesNotThrowAnyException());
    }

    @Test
    @DisplayName(
            "concurrencia: mientras se edita el paquete, la asignacion de sus negocios esta tomada y nadie la cambia")
    void laAsignacionEspera() throws Exception {
        UUID asignacion = UUID.fromString(uno(
                "SELECT id::text FROM publicidad.paquete_asignado_socio WHERE socio_comercial_id = ? AND vigente_hasta IS NULL",
                socio));
        frenada("editar el paquete", () -> assertThatThrownBy(() -> probar(ASIGNACION, asignacion))
                .isInstanceOfSatisfying(
                        SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("55P03")));
    }
}
