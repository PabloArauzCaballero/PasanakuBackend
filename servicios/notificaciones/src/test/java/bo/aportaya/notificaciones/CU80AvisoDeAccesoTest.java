package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador.Aviso;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador.Resultado;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-06 · el aviso de un cambio de acceso de operador que pide identidad ({@code identidad.aviso_de_acceso_solicitado},
 * CU-08) llega por correo a cada destinatario, una sola vez (CU-80).
 *
 * <p>Contra la base real, con el ROL REAL del servicio ({@code svc_notificaciones}) y con el catalogo SEMBRADO de verdad:
 * la prueba aplica {@code sql/60_semillas/15-eventos-y-plantillas.sql}, el mismo archivo que siembra los entornos (y que
 * es idempotente). El borde Kafka se prueba aparte (ConsumidorDeAvisosDeAccesoTest); aca entra el aviso ya leido.
 * <b>Doble declarado</b> (regla 65): no hay broker ni productor real; el contrato del sobre es el de
 * {@code EnvelopeDeEvento} y la carga v1 la de CU-08. Datos sinteticos ({@code @ejemplo.test}).
 */
class CU80AvisoDeAccesoTest extends BaseDeNotificaciones {

    private static AvisoDeAccesoDeOperador avisos;

    private static String semilla;

    @BeforeAll
    static void leerElCatalogoReal() throws IOException {
        semilla =
                Files.readString(raiz().resolve("sql/60_semillas/15-eventos-y-plantillas.sql"), StandardCharsets.UTF_8);
        avisos = new AvisoDeAccesoDeOperador(
                new Datos(dsl), new NotificacionRepositorio(), despachoCU, Reloj.delSistema());
    }

    @Test
    @DisplayName("Dado un aviso de acceso de operador pedido por identidad para un destinatario con correo verificado ·"
            + " Cuando notificaciones lo consume · Entonces el destinatario tiene en su bandeja una notificación"
            + " ACCESO_DE_OPERADOR_CAMBIADO con la acción legible")
    void avisoConCorreoVerificado() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            fixtura.canalVerificado(
                    afectado, "CORREO", "op-" + afectado.toString().substring(0, 8) + "@ejemplo.test");
            UUID eventoId = UUID.randomUUID();

            Resultado resultado = comoServicio(() -> avisos.registrar(eventoId, aviso(afectado, List.of(afectado))));

            assertThat(resultado).isEqualTo(Resultado.DESPACHADO);
            assertThat(notificacionesDe(afectado)).isEqualTo(1);
            assertThat((String) dsl.fetchValue(
                            """
                            SELECT b.resumen FROM notificaciones.bandeja_entrada b
                            JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                            JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                            WHERE b.usuario_id = ? AND e.tipo = 'ACCESO_DE_OPERADOR_CAMBIADO'
                            """,
                            afectado))
                    .contains("rol asignado")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName("correcto: al dueño le dice que cambió SU acceso; a cumplimiento, que cambió el de otra persona")
    void cadaUnoSuTexto() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            UUID oficial = fixtura.usuario();
            for (UUID persona : List.of(afectado, oficial)) {
                fixtura.canalVerificado(
                        persona, "CORREO", "op-" + persona.toString().substring(0, 8) + "@ejemplo.test");
            }

            comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(afectado, List.of(afectado, oficial))));

            assertThat(resumenDe(afectado))
                    .startsWith("Cambió tu acceso")
                    .contains("rol asignado")
                    .doesNotContain("otra persona");
            assertThat(resumenDe(oficial))
                    .startsWith("Cambió el acceso de otra persona del equipo")
                    .contains("Bitácora de accesos")
                    .doesNotContain(afectado.toString());
        });
    }

    private static String resumenDe(UUID usuario) {
        return (String)
                dsl.fetchValue("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario);
    }

    @Test
    @DisplayName(
            "Dado el aviso «alguien intentó abrir una cuenta con tus datos» para su dueño con correo verificado · Cuando notificaciones lo consume · Entonces el dueño recibe UNA notificación sin variables sin resolver, y la segunda entrega del mismo evento no crea otra")
    void avisoDeAltaAjena() {
        enTransaccionQueSeDeshace(() -> {
            UUID duenio = fixtura.usuario();
            fixtura.canalVerificado(duenio, "CORREO", "du-" + duenio.toString().substring(0, 8) + "@ejemplo.test");
            UUID eventoId = UUID.randomUUID();
            Aviso aviso = Aviso.deV1(
                    "1",
                    "ALTA_CON_TUS_DATOS_INTENTADA",
                    "CORREO",
                    "ALTA_CON_TUS_DATOS_INTENTADA",
                    duenio,
                    List.of(duenio),
                    UUID.randomUUID());

            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso))).isEqualTo(Resultado.DESPACHADO);
            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso))).isEqualTo(Resultado.DUPLICADO);

            assertThat((Integer) dsl.fetchValue(
                            """
                            SELECT count(*)::int FROM notificaciones.notificacion n
                            JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                            WHERE n.usuario_id = ? AND e.tipo = 'ALTA_CON_TUS_DATOS_INTENTADA'
                            """,
                            duenio))
                    .isEqualTo(1);
            assertThat((String) dsl.fetchValue(
                            """
                            SELECT b.resumen FROM notificaciones.bandeja_entrada b
                            JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                            JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                            WHERE b.usuario_id = ? AND e.tipo = 'ALTA_CON_TUS_DATOS_INTENTADA'
                            """,
                            duenio))
                    .contains("intentó abrir una cuenta")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName(
            "Dado un aviso con un tipo notificable fuera de los dos conocidos · Cuando se construye · Entonces se rechaza sin consumir")
    void tipoNotificableDesconocido() {
        UUID duenio = UUID.randomUUID();
        assertThatThrownBy(
                        () -> new Aviso("ALTA", duenio, List.of(duenio), UUID.randomUUID(), "ALTA_CON_DATOS_DE_OTRO"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Dado el mismo aviso de acceso entregado dos veces · Cuando notificaciones lo consume otra vez ·"
            + " Entonces no se crea una segunda notificación")
    void elMismoAvisoDosVeces() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            UUID oficial = fixtura.usuario();
            fixtura.canalVerificado(
                    afectado, "CORREO", "op-" + afectado.toString().substring(0, 8) + "@ejemplo.test");
            fixtura.canalVerificado(
                    oficial, "CORREO", "oc-" + oficial.toString().substring(0, 8) + "@ejemplo.test");
            UUID eventoId = UUID.randomUUID();
            Aviso aviso = aviso(afectado, List.of(afectado, oficial));

            Resultado primero = comoServicio(() -> avisos.registrar(eventoId, aviso));
            Resultado segundo = comoServicio(() -> avisos.registrar(eventoId, aviso));

            assertThat(primero).isEqualTo(Resultado.DESPACHADO);
            assertThat(segundo).isEqualTo(Resultado.DUPLICADO);
            assertThat(notificacionesDe(afectado)).isEqualTo(1);
            assertThat(notificacionesDe(oficial)).isEqualTo(1);
            assertThat((Integer) dsl.fetchValue(
                            "SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", eventoId))
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dado un aviso de acceso para un destinatario sin correo verificado · Cuando notificaciones lo consume ·"
                    + " Entonces no se crea la notificación y queda el rastro de que no salió")
    void sinCorreoVerificado() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = fixtura.usuario();
            UUID eventoId = UUID.randomUUID();

            Resultado resultado = comoServicio(() -> avisos.registrar(eventoId, aviso(afectado, List.of(afectado))));

            assertThat(resultado).isEqualTo(Resultado.DESPACHADO);
            assertThat(notificacionesDe(afectado)).isZero();
            assertThat((Integer) dsl.fetchValue(
                            """
                            SELECT count(*)::int FROM notificaciones.evento_dominio
                            WHERE tipo = 'notificaciones.notificacion_suprimida' AND payload->>'usuarioId' = ?
                            """,
                            afectado.toString()))
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "rechaza un aviso de acceso de otra versión, de otro canal o sin destinatarios, sin darlo por consumido")
    void rechazaLoQueNoEsLaV1() {
        enTransaccionQueSeDeshace(() -> {
            UUID afectado = UUID.randomUUID();
            UUID correlacion = UUID.randomUUID();
            assertThatThrownBy(() -> Aviso.deV1(
                            "2",
                            "ACCESO_DE_OPERADOR_CAMBIADO",
                            "CORREO",
                            "ROL_ASIGNADO",
                            afectado,
                            List.of(afectado),
                            correlacion))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Aviso.deV1(
                            "1",
                            "ACCESO_DE_OPERADOR_CAMBIADO",
                            "SMS",
                            "ROL_ASIGNADO",
                            afectado,
                            List.of(afectado),
                            correlacion))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Aviso.deV1(
                            "1",
                            "ACCESO_DE_OPERADOR_CAMBIADO",
                            "CORREO",
                            "ROL_ASIGNADO",
                            afectado,
                            List.of(),
                            correlacion))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> Aviso.deV1(
                            "1", "OTRO_EVENTO", "CORREO", "ROL_ASIGNADO", afectado, List.of(afectado), correlacion))
                    .isInstanceOf(IllegalArgumentException.class);
            // Un aviso valido sin event_id tampoco entra: sin el no hay idempotencia.
            assertThatThrownBy(() -> comoServicio(() -> avisos.registrar(null, aviso(afectado, List.of(afectado)))))
                    .isInstanceOf(NullPointerException.class);
            assertThat(notificacionesDe(afectado)).isZero();
        });
    }

    private static Aviso aviso(UUID afectado, List<UUID> destinatarios) {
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
