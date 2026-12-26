package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador.Aviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;

/** Lo comun a las pruebas del aviso de acceso: el catalogo real sembrado, el rol del servicio y nada comprometido. */
abstract class BaseDeAvisoDeAcceso extends BaseDeNotificaciones {

    protected static AvisoDeAccesoDeOperador avisos;

    private static String semilla;

    @BeforeAll
    static void leerElCatalogoReal() throws IOException {
        semilla =
                Files.readString(raiz().resolve("sql/60_semillas/15-eventos-y-plantillas.sql"), StandardCharsets.UTF_8);
        avisos = new AvisoDeAccesoDeOperador(
                new Datos(dsl), new NotificacionRepositorio(), despachoCU, Reloj.delSistema());
    }

    protected static Aviso aviso(UUID afectado, List<UUID> destinatarios) {
        return Aviso.deV1(
                "1",
                "ACCESO_DE_OPERADOR_CAMBIADO",
                "CORREO",
                "ROL_ASIGNADO",
                afectado,
                destinatarios,
                UUID.randomUUID());
    }

    /**
     * Cada escenario corre en UNA transaccion que se deshace: se siembra el catalogo real (sin dejarlo comprometido en el
     * contenedor compartido, que otras clases recorren entero), el caso de uso corre con el rol del servicio y las
     * verificaciones leen como el dueno dentro de la misma transaccion.
     */
    protected static void enTransaccionQueSeDeshace(Runnable escenario) {
        transaccion.execute(estado -> {
            estado.setRollbackOnly();
            dsl.connection(c -> {
                try (var st = c.createStatement()) {
                    st.execute("SET LOCAL search_path TO notificaciones");
                    st.execute(semilla);
                }
            });
            // Fusion con B-42 (EJEC-12, 2026-12-02): CU-80 pregunta la ruta ANTES de escribir y, sin proveedor activo
            // del canal, el aviso no sale (AP-CU80, `notificacion_suprimida`). La semilla real deja CORREO_SMTP
            // inactivo hasta que operaciones lo encienda, asi que el escenario declara esa precondicion: un proveedor
            // de correo activo, dentro de la misma transaccion que se deshace.
            fixtura.proveedor(
                    "CORREO_ACCESO_" + UUID.randomUUID().toString().substring(0, 8),
                    "CORREO",
                    3,
                    new java.math.BigDecimal("0.0200"),
                    100,
                    true);
            escenario.run();
            return null;
        });
    }

    protected static <T> T comoServicio(Supplier<T> acto) {
        dsl.execute("SET LOCAL ROLE svc_notificaciones");
        try {
            return acto.get();
        } finally {
            dsl.execute("SET LOCAL ROLE NONE");
        }
    }

    protected static int notificacionesDe(UUID usuario) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM notificaciones.notificacion n
                JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                WHERE n.usuario_id = ? AND e.tipo = 'ACCESO_DE_OPERADOR_CAMBIADO'
                """,
                usuario);
    }

    private static Path raiz() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.exists(dir.resolve("sql/aplicar.sql"))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new IllegalStateException("no se encontro la raiz del repositorio (sql/aplicar.sql)");
        }
        return dir;
    }
}
