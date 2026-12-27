package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDeUmbralCruzado;
import bo.aportaya.notificaciones.aplicacion.AvisoDeUmbralCruzado.Aviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98, D4: el correo del umbral cruzado. Base real, rol del servicio y catalogo sembrado. Sin broker ni proveedor. */
class CU80AvisoDeUmbralTest extends BaseDeNotificaciones {

    private static AvisoDeUmbralCruzado avisos;
    private static String semilla;
    private static final Set<UUID> SIN_PERMISO = new HashSet<>();
    private static final List<String> PIDE = List.of("TABLERO_RIESGOS_VER");

    @BeforeAll
    static void leerElCatalogoReal() throws IOException {
        semilla =
                Files.readString(raiz().resolve("sql/60_semillas/15-eventos-y-plantillas.sql"), StandardCharsets.UTF_8);
        avisos = new AvisoDeUmbralCruzado(
                new Datos(dsl), new NotificacionRepositorio(), despachoCU, (p, pide, c) -> !SIN_PERMISO.contains(p));
    }

    @Test
    @DisplayName(
            "Dado un umbral cruzado con su evento · Cuando se consume dos veces · Entonces sale un solo correo a quien lo puso, sin cifras")
    void unCorreo() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = fixtura.usuario();
            fixtura.canalVerificado(quien, "CORREO", "um-" + quien.toString().substring(0, 8) + "@ejemplo.test");
            UUID evento = UUID.randomUUID();
            var aviso = new Aviso(quien, "TASA_MORA", "Tasa de mora", PIDE, UUID.randomUUID());

            assertThat(comoServicio(() -> avisos.registrar(evento, aviso))).isTrue();
            assertThat(comoServicio(() -> avisos.registrar(evento, aviso))).isFalse();

            var correos = dsl.fetch(
                    """
                    SELECT e.contenido_enviado FROM notificaciones.envio_notificacion e
                      JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                     WHERE n.usuario_id = ?
                    """,
                    quien);
            assertThat(correos).hasSize(1);
            assertThat(correos.get(0).get(0, String.class))
                    .contains("Tasa de mora (TASA_MORA)")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName("rechaza mandar el correo a quien ya no tiene el permiso que ve el indicador")
    void sinPermisoNoSale() {
        enTransaccionQueSeDeshace(() -> {
            UUID quien = fixtura.usuario();
            fixtura.canalVerificado(quien, "CORREO", "um-" + quien.toString().substring(0, 8) + "@ejemplo.test");
            SIN_PERMISO.add(quien);
            var aviso = new Aviso(quien, "TASA_MORA", "Tasa de mora", PIDE, UUID.randomUUID());

            assertThat(comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso)))
                    .isFalse();

            assertThat(dsl.fetch("SELECT 1 FROM notificaciones.notificacion WHERE usuario_id = ?", quien))
                    .isEmpty();
        });
    }

    /**
     * Cada escenario corre en UNA transaccion que se deshace: se siembra el catalogo real (sin dejarlo comprometido en el
     * contenedor compartido, que otras clases recorren entero), el caso de uso corre con el rol del servicio y las
     * verificaciones leen como el dueno dentro de la misma transaccion.
     */
    private static void enTransaccionQueSeDeshace(Runnable escenario) {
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
                    "CORREO_ALARMA_" + UUID.randomUUID().toString().substring(0, 8),
                    "CORREO",
                    3,
                    new java.math.BigDecimal("0.0200"),
                    100,
                    true);
            escenario.run();
            return null;
        });
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        dsl.execute("SET LOCAL ROLE svc_notificaciones");
        try {
            return acto.get();
        } finally {
            dsl.execute("SET LOCAL ROLE NONE");
        }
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
