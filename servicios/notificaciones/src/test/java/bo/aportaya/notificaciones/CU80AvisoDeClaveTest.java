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
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-09 §4-§5 · «tu contraseña cambió» sale por TODOS los canales que la persona ya tenia, una sola vez (CU-80). Contra la base
 * real, con el rol {@code svc_notificaciones} y el catalogo sembrado de verdad. Doble declarado (regla 65): no hay broker; la
 * carga es la v1 que emite identidad. Todo corre en una transaccion que se deshace.
 */
class CU80AvisoDeClaveTest extends BaseDeNotificaciones {

    private static final Instant A_LAS_DIEZ = Instant.parse("2026-12-25T14:00:00Z");

    private static AvisoDeAccesoDeOperador avisos;
    private static String semilla;

    @BeforeAll
    static void leerElCatalogoReal() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        semilla = Files.readString(raiz.resolve("sql/60_semillas/15-eventos-y-plantillas.sql"));
        avisos = new AvisoDeAccesoDeOperador(
                new Datos(dsl), new NotificacionRepositorio(), despachoCU, Reloj.fijo(A_LAS_DIEZ));
    }

    @Test
    @DisplayName(
            "Dada una persona que recuperó su clave y tiene teléfono y correo vinculados · Cuando notificaciones recibe el aviso dos veces · Entonces sale una vez por la bandeja, una por el teléfono y una por el correo · Y su bandeja tiene una sola fila")
    void porTodosSusCanales() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            String corto = persona.toString().substring(0, 8);
            fixtura.canalVerificado(persona, "CORREO", "pe-" + corto + "@ejemplo.test");
            fixtura.canalVerificado(persona, "PUSH", "ficha-sintetica-" + corto);
            UUID eventoId = UUID.randomUUID();

            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso(persona))))
                    .isEqualTo(Resultado.DESPACHADO);
            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso(persona))))
                    .isEqualTo(Resultado.DUPLICADO);

            assertThat(canales(persona)).containsExactlyInAnyOrder("IN_APP", "PUSH", "CORREO");
            var resumenes = dsl.fetch(
                            "SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                    .getValues("resumen", String.class);
            assertThat(resumenes).hasSize(1);
            assertThat(resumenes.get(0))
                    .contains(
                            "Cambiaste la contraseña el 25/12/2026 10:00 desde la app, con un código enviado a tu correo")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName(
            "Dada una persona que recuperó su clave sin teléfono ni correo vinculados · Cuando notificaciones recibe el aviso · Entonces queda en su bandeja")
    void soloEnLaBandeja() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            assertThat(comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(persona))))
                    .isEqualTo(Resultado.DESPACHADO);
            assertThat(canales(persona)).containsExactly("IN_APP");
        });
    }

    @Test
    @DisplayName(
            "Dada una persona que cambió su clave con la sesión abierta · Cuando notificaciones recibe el aviso · Entonces su bandeja dice que la cambió con la contraseña anterior")
    void cambioPropio() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            comoServicio(() -> avisos.registrar(UUID.randomUUID(), aviso(persona, "CLAVE_CAMBIADA")));
            assertThat(dsl.fetch("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                            .getValues("resumen", String.class))
                    .singleElement()
                    .asString()
                    .contains("con tu contraseña anterior")
                    .doesNotContain("código");
        });
    }

    @Test
    @DisplayName(
            "evento duplicado · el aviso de varios ingresos fallidos sale por todos sus canales, una vez, y dice que hacer")
    void intentosDeIngreso() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            UUID eventoId = UUID.randomUUID();
            var aviso = Aviso.deV1(
                    "1",
                    "INTENTOS_DE_INGRESO",
                    "IN_APP",
                    "INGRESO_FALLIDO_REPETIDO",
                    persona,
                    List.of(persona),
                    UUID.randomUUID());
            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso))).isEqualTo(Resultado.DESPACHADO);
            assertThat(comoServicio(() -> avisos.registrar(eventoId, aviso))).isEqualTo(Resultado.DUPLICADO);
            assertThat(dsl.fetch("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                            .getValues("resumen", String.class))
                    .singleElement()
                    .asString()
                    .contains("25/12/2026 10:00", "Tu cuenta sigue funcionando")
                    .doesNotContain("{{");
        });
    }

    @Test
    @DisplayName(
            "Dada una persona a la que le están por devolver la cuenta a otro correo · Cuando notificaciones recibe el aviso · Entonces sale por todos sus canales con la fecha en que se habilita")
    void recuperacionEnEspera() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = fixtura.usuario();
            fixtura.canalVerificado(
                    persona, "PUSH", "ficha-" + persona.toString().substring(0, 8));
            comoServicio(() -> avisos.registrar(UUID.randomUUID(), enEspera(persona, "2026-12-26T14:00:00Z")));
            assertThat(dsl.fetch("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", persona)
                            .getValues("resumen", String.class))
                    .singleElement()
                    .asString()
                    .contains("26/12/2026 10:00")
                    .doesNotContain("{{");
            assertThat(dsl.fetchCount(
                            org.jooq.impl.DSL.table("notificaciones.notificacion"),
                            org.jooq.impl.DSL.condition("usuario_id = ?", persona)))
                    .isGreaterThanOrEqualTo(2);
        });
    }

    @Test
    @DisplayName(
            "cuadre: un caso en vivo sin resolver le llega a cada persona que supervisa, con la fecha en que vencio")
    void recuperacionSinResolver() {
        enTransaccionQueSeDeshace(() -> {
            var supervisan = List.of(fixtura.usuario(), fixtura.usuario());
            comoServicio(() -> avisos.registrar(
                    UUID.randomUUID(),
                    Aviso.deV1(
                            "1",
                            "RECUPERACION_ASISTIDA_SIN_RESOLVER",
                            "IN_APP",
                            "RECUPERACION_SIN_RESOLVER",
                            UUID.randomUUID(),
                            supervisan,
                            UUID.randomUUID(),
                            java.time.OffsetDateTime.parse("2026-12-26T14:00:00Z"))));
            for (UUID quien : supervisan) {
                assertThat(dsl.fetch("SELECT resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", quien)
                                .getValues("resumen", String.class))
                        .singleElement()
                        .asString()
                        .contains("26/12/2026 10:00")
                        .doesNotContain("{{");
            }
        });
    }

    @Test
    @DisplayName("rechaza · el aviso de una recuperacion que no dice desde cuando se rechaza sin consumir")
    void sinFecha() {
        assertThatThrownBy(() -> enEspera(UUID.randomUUID(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Aviso enEspera(UUID persona, String desde) {
        return Aviso.deV1(
                "1",
                "RECUPERACION_ASISTIDA_EN_ESPERA",
                "IN_APP",
                "RECUPERACION_EN_ESPERA",
                persona,
                List.of(persona),
                UUID.randomUUID(),
                desde == null ? null : java.time.OffsetDateTime.parse(desde));
    }

    @Test
    @DisplayName("rechaza · el aviso de clave con el canal de otro aviso se rechaza sin consumir")
    void conCanalAjeno() {
        UUID persona = UUID.randomUUID();
        assertThatThrownBy(() -> Aviso.deV1(
                        "1", "CONTRASENA_CAMBIADA", "CORREO", "CLAVE_RECUPERADA", persona, List.of(persona), persona))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Aviso aviso(UUID persona) {
        return aviso(persona, "CLAVE_RECUPERADA");
    }

    private static Aviso aviso(UUID persona, String accion) {
        return Aviso.deV1("1", "CONTRASENA_CAMBIADA", "IN_APP", accion, persona, List.of(persona), UUID.randomUUID());
    }

    private static List<String> canales(UUID persona) {
        return dsl.fetch(
                        """
                        SELECT split_part(n.clave_deduplicacion, ':', 3) AS canal FROM notificaciones.notificacion n
                        JOIN notificaciones.evento_notificable e ON e.id = n.evento_id
                        WHERE n.usuario_id = ? AND e.tipo = 'CONTRASENA_CAMBIADA'
                        """,
                        persona)
                .getValues("canal", String.class);
    }

    private static void enTransaccionQueSeDeshace(Runnable escenario) {
        transaccion.execute(estado -> {
            estado.setRollbackOnly();
            dsl.connection(c -> {
                try (var st = c.createStatement()) {
                    st.execute("SET LOCAL search_path TO notificaciones");
                    st.execute(semilla);
                }
            });
            // La semilla deja los proveedores externos apagados hasta que operaciones los encienda.
            for (String canal : List.of("IN_APP", "PUSH", "CORREO")) {
                fixtura.proveedor(
                        canal + "_" + UUID.randomUUID().toString().substring(0, 8),
                        canal,
                        3,
                        new BigDecimal("0.0100"),
                        100,
                        true);
            }
            escenario.run();
            return null;
        });
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        dsl.execute("SET LOCAL ROLE svc_notificaciones");
        try {
            return acto.get();
        } finally {
            dsl.execute("RESET ROLE");
        }
    }
}
