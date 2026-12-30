package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU45AtenderRequerimiento.EntradaRequerimiento;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * R-UIF-15 · la respuesta a una autoridad la prepara una persona y la aprueba otra. Con el rol real del servicio
 * ({@code svc_cumplimiento}, RLS forzada); los ataques directos a la base tambien van con ese rol.
 */
class CU45DosPersonasRolRealTest extends EscenarioDeAcciones {

    private static final String URL = "https://oficios.example/r/1";
    private static final String HUELLA = "b".repeat(64);
    private static final String OTRA_HUELLA = "c".repeat(64);

    private ContextoSesion prepara;
    private ContextoSesion aprueba;
    private UUID oficio;

    @BeforeEach
    void unOficioRegistrado() {
        prepara = operador(fixtura.usuario());
        aprueba = operador(fixtura.usuario());
        oficio = registrar(prepara, OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
    }

    @Test
    @DisplayName(
            "Dada una respuesta preparada · Cuando la aprueba otra persona · Entonces sale, y queda quien registro, quien preparo y quien aprobo")
    void dosFirmas() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        assertThat(estado()).isEqualTo("EN_PROCESO");
        assertThat(eventos("cumplimiento.requerimiento_respondido"))
                .as("todavia no salio")
                .isZero();

        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.requerimiento_autoridad
                         WHERE id = ? AND estado = 'RESPONDIDO' AND registrado_por = ? AND preparada_por = ? AND respondido_por = ?
                        """,
                        oficio,
                        prepara.usuarioId(),
                        prepara.usuarioId(),
                        aprueba.usuarioId()))
                .isEqualTo(1);
        assertThat(eventos("cumplimiento.requerimiento_respondido")).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una respuesta · Cuando la aprueba quien la preparo · Entonces AP-CU45-06 y no sale")
    void quienPreparaNoAprueba() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara)));
        assertThat(estado()).isEqualTo("EN_PROCESO");
    }

    @Test
    @DisplayName("Dado un oficio sin respuesta · Cuando se aprueba o se consulta · Entonces AP-CU45-07")
    void sinRespuestaNoHayQueAprobar() {
        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().respuestaPreparada(oficio, aprueba)));
    }

    @Test
    @DisplayName(
            "Dada una respuesta vista · Cuando la reemplazan antes de aprobarla · Entonces AP-CU45-08, y quien la reemplazo no aprueba la suya")
    void seApruebaLoQueSeVio() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        String otra = "https://oficios.example/r/2";
        comoServicio(() -> acciones().prepararRespuesta(oficio, otra, HUELLA, prepara));
        rechazaCon("AP-CU45-08", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));

        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, aprueba));
        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara));
        assertThat(estado()).isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName(
            "Dado el mismo enlace con otro archivo · Cuando se aprueba con la huella de lo revisado · Entonces AP-CU45-08 y no sale")
    void cambiarElArchivoSeNota() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        rechazaCon(
                "AP-CU45-08", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, OTRA_HUELLA, aprueba)));

        assertThat(estado()).isEqualTo("EN_PROCESO");
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.requerimiento_autoridad WHERE id = ? AND hash_respuesta = ?",
                        oficio,
                        HUELLA))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una respuesta aprobada · Cuando se quiere preparar o aprobar otra · Entonces AP-CU45-01")
    void loRespondidoNoSeReabre() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));

        rechazaCon(
                "AP-CU45-01",
                () -> comoServicio(() -> acciones().prepararRespuesta(oficio, URL + "0", HUELLA, aprueba)));
        rechazaCon(
                "AP-CU45-01",
                () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL + "0", HUELLA, aprueba)));
        comoServicio(() -> {
            oficioCU.anotarBloqueo(oficio, null, aprueba);
            return null;
        });
        assertThat(estado())
                .as("anotar el bloqueo no reabre un oficio respondido")
                .isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName(
            "Dado un oficio de antes de la regla, sin quien lo registro · Cuando se responde · Entonces tambien necesita dos personas")
    void elOficioViejoTambien() {
        dslFixtura.transaction(antes -> {
            antes.dsl().execute("SET LOCAL session_replication_role = replica");
            antes.dsl()
                    .execute(
                            "UPDATE cumplimiento.requerimiento_autoridad SET registrado_por = NULL, estado = 'EN_PROCESO' WHERE id = ?",
                            oficio);
        });

        rechazaCon("AP-CU45-07", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba)));
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        rechazaCon("AP-CU45-06", () -> comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, prepara)));
        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        assertThat(estado()).isEqualTo("RESPONDIDO");
    }

    @Test
    @DisplayName("Dada una respuesta preparada · Cuando se la consulta · Entonces queda en la bitacora quien la abrio")
    void laLecturaDejaRastro() {
        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));

        var vista = comoServicio(() -> acciones().respuestaPreparada(oficio, aprueba));

        assertThat(vista.respuestaUrl()).isEqualTo(URL);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.bitacora_evento
                         WHERE entidad = 'requerimiento_autoridad' AND entidad_id = ? AND accion = 'ACCESO_DATOS' AND actor_usuario_id = ?
                        """,
                        oficio,
                        aprueba.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el rol del servicio · Cuando escribe directo en la base salteando el caso de uso · Entonces R-UIF-15 lo rechaza")
    void laBaseTambienLoImpide() {
        String responde =
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', respondido_en = now(), respondido_por = ? WHERE id = ?";
        rechazaLaBase(prepara, responde, prepara.usuarioId(), oficio);
        // Sin responder no se archiva ni se corre el plazo: las dos cosas apagarian la alarma.
        rechazaLaBase(
                prepara, "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'ARCHIVADO' WHERE id = ?", oficio);
        rechazaLaBase(
                prepara,
                "UPDATE cumplimiento.requerimiento_autoridad SET plazo_respuesta = plazo_respuesta + interval '30 days' WHERE id = ?",
                oficio);

        comoServicio(() -> acciones().prepararRespuesta(oficio, URL, HUELLA, prepara));
        rechazaLaBase(prepara, responde, prepara.usuarioId(), oficio);
        // Firmar con el nombre de otra persona tampoco.
        rechazaLaBase(prepara, responde, aprueba.usuarioId(), oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET preparada_por = ?, respuesta_url = 'x' WHERE id = ?",
                prepara.usuarioId(),
                oficio);
        // Cambiar la respuesta en la misma escritura que la aprueba.
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', respuesta_url = 'x', respondido_en = now(), respondido_por = ? WHERE id = ?",
                aprueba.usuarioId(),
                oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET registrado_por = ? WHERE id = ?",
                aprueba.usuarioId(),
                oficio);

        // Cambiar solo la huella en la escritura que aprueba, o dejar una respuesta preparada sin huella.
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET estado = 'RESPONDIDO', hash_respuesta = ?, respondido_en = now(), respondido_por = ? WHERE id = ?",
                OTRA_HUELLA,
                aprueba.usuarioId(),
                oficio);
        rechazaLaBase(
                prepara, "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = NULL WHERE id = ?", oficio);
        rechazaLaBase(
                prepara,
                "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = 'no-es-una-huella' WHERE id = ?",
                oficio);

        comoServicio(() -> acciones().aprobarRespuesta(oficio, URL, HUELLA, aprueba));
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET hash_respuesta = ? WHERE id = ?",
                OTRA_HUELLA,
                oficio);
        rechazaLaBase(
                aprueba,
                "UPDATE cumplimiento.requerimiento_autoridad SET respondido_por = ?, respuesta_url = 'x' WHERE id = ?",
                aprueba.usuarioId(),
                oficio);
    }

    @Test
    @DisplayName(
            "Dado un oficio que vence manana y otro en cinco dias · Cuando corre la alarma · Entonces cuenta solo el primero, hasta que sale")
    void laAlarmaAvisaAntesDelPlazo() throws IOException {
        int antes = porVencer();
        UUID urgente = registrar(prepara, OffsetDateTime.now(ZoneOffset.UTC).plusDays(1));
        assertThat(porVencer()).isEqualTo(antes + 1);

        comoServicio(() -> acciones().prepararRespuesta(urgente, URL, HUELLA, prepara));
        assertThat(porVencer()).as("falta la segunda firma: sigue avisando").isEqualTo(antes + 1);

        comoServicio(() -> acciones().aprobarRespuesta(urgente, URL, HUELLA, aprueba));
        assertThat(porVencer()).isEqualTo(antes);
    }

    @Test
    @DisplayName("rls: la alarma lee por una funcion que solo cuenta, y ningun servicio puede llamarla")
    void soloLasAlarmasCuentan() {
        assertThat(dslFixtura
                        .fetchSingle(
                                """
                                SELECT count(*) FROM pg_roles
                                 WHERE rolname LIKE 'svc\\_%'
                                   AND has_function_privilege(oid, 'aportes.fn_ops_requerimientos_por_vencer(integer)', 'EXECUTE')
                                """)
                        .get(0, Integer.class))
                .isZero();
    }

    /** El detector tal como esta en el archivo de alarmas, con el umbral declarado ahi. */
    @SuppressWarnings("unchecked")
    private static int porVencer() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        Map<String, Object> alarmas = new Yaml().load(Files.readString(raiz.resolve("despliegue/alertas/reglas.yml")));
        String detector = ((List<Map<String, Object>>) alarmas.get("reglas"))
                .stream()
                        .filter(r -> "requerimiento_por_vencer".equals(r.get("nombre")))
                        .map(r -> (String) r.get("detector"))
                        .findFirst()
                        .orElseThrow();
        Object horas = ((Map<String, Object>) alarmas.get("parametros")).get("requerimiento_horas");
        return dslFixtura
                .fetchSingle(detector.replace(":requerimiento_horas", String.valueOf(horas)))
                .get(0, Integer.class);
    }

    private UUID registrar(ContextoSesion quien, OffsetDateTime plazo) {
        UUID id = comoServicio(() -> acciones()
                        .registrarRequerimiento(
                                new EntradaRequerimiento(
                                        "FISCALIA",
                                        "DOS-" + UUID.randomUUID().toString().substring(0, 10),
                                        plazo,
                                        null,
                                        "Movimientos de enero a junio de 2026, sinteticos",
                                        "https://oficios.example/1",
                                        "a".repeat(64),
                                        false),
                                quien))
                .salida();
        return borrarAlTerminar("requerimiento_autoridad", id);
    }

    private String estado() {
        return dslFixtura
                .fetchSingle("SELECT estado FROM cumplimiento.requerimiento_autoridad WHERE id = ?", oficio)
                .get(0, String.class);
    }

    private int eventos(String tipo) {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                tipo,
                oficio);
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return acto.get();
        });
    }

    private static void rechazaLaBase(ContextoSesion quien, String sql, Object... valores) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> comoServicio(() -> {
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'BACKOFFICE', true)",
                            quien.usuarioId().toString());
                    return dsl.execute(sql, valores);
                }))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("R-UIF-15");
    }
}
