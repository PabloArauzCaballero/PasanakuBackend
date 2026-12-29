package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas.Alarma;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas.Aviso;
import bo.aportaya.notificaciones.dominio.ParticionDeEnvio;
import bo.aportaya.notificaciones.dominio.PrioridadDelCorreo;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-80 · condicion 173: el correo de las alarmas criticas a los superusuarios. Base real, rol del servicio y catalogo sembrado
 * de verdad. Doble declarado: no hay broker ni proveedor de correo; el borde Kafka se prueba aparte.
 */
class CU80AvisoDeAlarmasTest extends BaseDeNotificaciones {

    private static AvisoDeAlarmas avisos;
    private static String semilla;

    @BeforeAll
    static void leerElCatalogoReal() throws IOException {
        semilla =
                Files.readString(raiz().resolve("sql/60_semillas/15-eventos-y-plantillas.sql"), StandardCharsets.UTF_8);
        avisos = new AvisoDeAlarmas(new Datos(dsl), new NotificacionRepositorio(), despachoCU);
    }

    private static Aviso aviso(UUID... destinatarios) {
        return new Aviso(
                List.of(new Alarma("ALR-16", "DISPARADA", false), new Alarma("ALR-07", "RESUELTA", false)),
                List.of(destinatarios),
                UUID.randomUUID());
    }

    private static UUID conCorreo() {
        UUID usuario = fixtura.usuario();
        fixtura.canalVerificado(usuario, "CORREO", "su-" + usuario.toString().substring(0, 8) + "@ejemplo.test");
        return usuario;
    }

    @Test
    @DisplayName(
            "Dadas dos alarmas en un pedido · Cuando notificaciones lo consume dos veces · Entonces cada superusuario tiene un solo correo con las dos, sin variables sin resolver")
    void unCorreoPorPersona() {
        enTransaccionQueSeDeshace(() -> {
            UUID uno = conCorreo();
            UUID otro = conCorreo();
            UUID evento = UUID.randomUUID();
            Aviso pedido = aviso(uno, otro);

            assertThat(comoServicio(() -> avisos.registrar(evento, pedido))).isTrue();
            assertThat(comoServicio(() -> avisos.registrar(evento, pedido))).isFalse();

            assertThat(notificacionesDe(uno)).isEqualTo(1);
            assertThat(notificacionesDe(otro)).isEqualTo(1);
            assertThat((String) dsl.fetchValue(
                            "SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", uno))
                    .contains("ALR-16 (empezó), ALR-07 (se resolvió)")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName(
            "Dado un superusuario sin correo comprobado · Cuando notificaciones consume el pedido · Entonces a él no le sale y queda el rastro, y a los demás sí")
    void sinCorreoComprobado() {
        enTransaccionQueSeDeshace(() -> {
            UUID sin = fixtura.usuario();
            UUID con = conCorreo();

            comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(sin, con)));

            assertThat(notificacionesDe(sin)).isZero();
            assertThat(notificacionesDe(con)).isEqualTo(1);
            assertThat((Integer) dsl.fetchValue(
                            """
                            SELECT count(*)::int FROM notificaciones.evento_dominio
                            WHERE tipo = 'notificaciones.notificacion_suprimida' AND payload->>'usuarioId' = ?
                            """,
                            sin.toString()))
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dada la alarma de prueba · Cuando notificaciones consume el pedido · Entonces el correo dice que es una prueba")
    void laPruebaSeDicePrueba() {
        enTransaccionQueSeDeshace(() -> {
            UUID uno = conCorreo();
            var prueba = new Aviso(List.of(new Alarma("ALR-99", "DISPARADA", true)), List.of(uno), UUID.randomUUID());

            comoServicio(() -> avisos.registrar(UUID.randomUUID(), prueba));

            assertThat((String) dsl.fetchValue(
                            "SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", uno))
                    .contains("ALR-99 (es una prueba: no pasó nada)");
        });
    }

    @ParameterizedTest
    @CsvSource({
        "DISPARADA,false,Hay una alarma reservada de Cumplimiento sin atender.",
        "SIGUE,false,Hay una alarma reservada de Cumplimiento sin atender.",
        "RESUELTA,false,Ya no hay alarmas reservadas de Cumplimiento sin atender.",
        "DISPARADA,true,Es una prueba del aviso reservado de Cumplimiento: no pasó nada."
    })
    @DisplayName(
            "Dada una alarma reservada de Cumplimiento junto con otra · Cuando notificaciones consume el pedido · Entonces sale en un correo aparte que no dice cuál es")
    void laReservadaNoSeRevela(String situacion, boolean prueba, String texto) {
        enTransaccionQueSeDeshace(() -> {
            UUID uno = conCorreo();
            var pedido = new Aviso(
                    List.of(new Alarma("ALR-16", "DISPARADA", false), new Alarma("ALR-00", situacion, prueba)),
                    List.of(uno),
                    UUID.randomUUID());

            comoServicio(() -> avisos.registrar(UUID.randomUUID(), pedido));

            var correos = dsl.fetch(
                    """
                    SELECT v.asunto, e.contenido_enviado FROM notificaciones.envio_notificacion e
                      JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                      JOIN notificaciones.version_plantilla v ON v.id = e.version_plantilla_id
                     WHERE n.usuario_id = ? ORDER BY v.asunto
                    """,
                    uno);
            assertThat(correos).hasSize(2);
            assertThat(correos.get(0).get(1, String.class)).contains("ALR-16").doesNotContain("ALR-00", "reservada");
            assertThat(correos.get(1).get(0, String.class)).isEqualTo("Alarmas reservadas de Cumplimiento en AportaYa");
            assertThat(correos.get(1).get(1, String.class)).isEqualTo(texto);
        });
    }

    @Test
    @DisplayName("rechaza que las alarmas usen el cupo de los códigos de ingreso o el de los avisos a las personas")
    void noGastaElCupoDeLosCodigos() {
        enTransaccionQueSeDeshace(() -> {
            var fila = dsl.fetchSingle(
                    "SELECT tipo, categoria, es_obligatorio FROM notificaciones.evento_notificable WHERE tipo = 'ALARMA_CRITICA_DEL_SISTEMA'");
            assertThat(PrioridadDelCorreo.de(
                            fila.get(0, String.class), fila.get(1, String.class), fila.get(2, Boolean.class)))
                    .isEqualTo(PrioridadDelCorreo.ALARMA);
            assertThat(ParticionDeEnvio.para(fila.get(1, String.class)))
                    .as("no espera detras de lo comercial")
                    .isEqualTo("TRANSACCIONAL");
        });
    }

    @Test
    @DisplayName("rechaza un código o una situación que no conoce, y un pedido sin alarmas o sin destinatarios")
    void rechazaLoQueNoConoce() {
        UUID alguien = UUID.randomUUID();
        assertThatThrownBy(() -> new Alarma("Fulano debe Bs 100", "DISPARADA", false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Alarma("ALR-1", "OTRA", false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Aviso(List.of(), List.of(alguien), alguien))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> aviso()).isInstanceOf(IllegalArgumentException.class);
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

    private static int notificacionesDe(UUID usuario) {
        return (Integer) dsl.fetchValue(
                """
                SELECT count(*)::int FROM notificaciones.notificacion n
                JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                WHERE n.usuario_id = ? AND e.tipo = 'ALARMA_CRITICA_DEL_SISTEMA'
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
