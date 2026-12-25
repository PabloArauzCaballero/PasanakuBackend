package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales;
import bo.aportaya.identidad.dominio.TextoDePermisoDeAvisos;
import bo.aportaya.identidad.infraestructura.PermisoDeAvisosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-181 · dar y retirar el permiso, con el rol {@code svc_identidad} y la politica de fila de la persona. */
class CU181PermitirAvisosComercialesTest {

    private static DSLContext dsl;
    private static DSLContext fixtura;
    private static TransactionTemplate transaccion;
    private static CU181PermitirAvisosComerciales avisos;
    private ContextoSesion persona;

    @BeforeAll
    static void armar() {
        var c = BaseDePrueba.contenedor();
        var fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        fixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        avisos = new CU181PermitirAvisosComerciales(
                new Datos(dsl), new PermisoDeAvisosRepositorio(), new Outbox("identidad"), Reloj.delSistema());
    }

    @BeforeEach
    void alguien() {
        persona = alguienNuevo();
    }

    private static ContextoSesion alguienNuevo() {
        UUID id = new FixturaDeIdentidad(fixtura)
                .usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
        return ContextoSesion.de(id, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static <T> T comoServicio(Supplier<T> paso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return paso.get();
        });
    }

    private boolean permitir() {
        return comoServicio(
                        () -> avisos.permitir(TextoDePermisoDeAvisos.VERSION, "203.0.113.7", "app-de-prueba", persona))
                .desde()
                .isPresent();
    }

    private boolean retirar() {
        return comoServicio(() -> avisos.retirar(persona)).desde().isPresent();
    }

    private int filas(String condicion) {
        return fixtura.resultQuery(
                        """
                        SELECT count(*)::int FROM identidad.consentimiento
                         WHERE tipo = 'MARKETING' AND canal = 'PUSH' AND usuario_id = {0} AND ({1})
                        """,
                        DSL.val(persona.usuarioId()), DSL.condition(condicion))
                .fetchOne(0, int.class);
    }

    private List<String> hechos() {
        return fixtura.resultQuery(
                        """
                        SELECT payload->>'otorgado' FROM identidad.evento_dominio
                         WHERE tipo = 'identidad.consentimiento_marketing_cambiado' AND payload->>'usuarioId' = ?
                         ORDER BY payload->>'ocurridoEn'
                        """,
                        persona.usuarioId().toString())
                .fetch(0, String.class);
    }

    @Test
    @DisplayName("Apagado por omision: quien nunca decidio no lo permite, y retirar igual responde que no")
    void porOmision() {
        assertThat(comoServicio(() -> avisos.ver(persona)).desde()).isEmpty();
        assertThat(retirar()).isFalse();
        assertThat(filas("true")).isZero();
        assertThat(hechos()).isEmpty();
    }

    @Test
    @DisplayName("Permitir guarda la version y la huella del texto; repetirlo no agrega filas ni hechos")
    void permitirUnaVez() {
        assertThat(permitir()).isTrue();
        assertThat(permitir()).isTrue();
        assertThat(filas("otorgado AND revocado_en IS NULL AND version_documento = '" + TextoDePermisoDeAvisos.VERSION
                        + "' AND hash_documento = '" + TextoDePermisoDeAvisos.HUELLA + "'"))
                .isEqualTo(1);
        assertThat(hechos()).containsExactly("true");
    }

    @Test
    @DisplayName("Retirar y volver a permitir deja el historial: la fila anterior queda sellada con su fecha")
    void historial() {
        permitir();
        assertThat(retirar()).isFalse();
        assertThat(retirar()).isFalse();
        assertThat(permitir()).isTrue();
        assertThat(filas("revocado_en IS NOT NULL")).isEqualTo(1);
        assertThat(filas("revocado_en IS NULL")).isEqualTo(1);
        assertThat(hechos()).containsExactly("true", "false", "true");
    }

    @Test
    @DisplayName("Con una version del texto que ya no es la vigente no se guarda nada")
    void textoViejo() {
        assertThatThrownBy(() -> comoServicio(() -> avisos.permitir("0", "203.0.113.7", null, persona)))
                .isInstanceOf(ConflictoDeEstado.class);
        assertThat(filas("true")).isZero();
    }

    @Test
    @DisplayName("Dos toques a la vez dejan un solo permiso vigente y un solo hecho")
    void aLaVez() throws Exception {
        var barrera = new CyclicBarrier(2);
        Callable<Boolean> uno = () -> {
            barrera.await();
            return permitir();
        };
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var r : hilos.invokeAll(List.of(uno, uno))) {
                assertThat(r.get()).isTrue();
            }
        }
        assertThat(filas("true")).isEqualTo(1);
        assertThat(hechos()).containsExactly("true");
    }

    @Test
    @DisplayName("Lo que decide una persona no toca a otra ni sus otros consentimientos")
    void soloLoSuyo() {
        permitir();
        fixtura.execute(
                """
                INSERT INTO identidad.consentimiento (id, usuario_id, tipo, version_documento, hash_documento, otorgado,
                                                      fecha_hora, ip_origen, agente_usuario)
                VALUES (gen_random_uuid(), ?, 'TERMINOS', '1', repeat('b', 64), true, now(), '203.0.113.7', 'prueba')
                """,
                persona.usuarioId());
        var otra = alguienNuevo();
        assertThat(comoServicio(() -> avisos.retirar(otra)).desde()).isEmpty();
        assertThat(comoServicio(() -> avisos.ver(persona)).desde()).isPresent();
        retirar();
        assertThat(fixtura.resultQuery(
                                "SELECT count(*)::int FROM identidad.consentimiento WHERE usuario_id = ? AND tipo = 'TERMINOS' AND revocado_en IS NULL",
                                persona.usuarioId())
                        .fetchOne(0, int.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("El hecho lleva exactamente los campos del pacto con notificaciones")
    void pacto() throws Exception {
        permitir();
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        var json = new ObjectMapper();
        var ejemplo = json.readTree(Files.readString(
                        raiz.resolve("contratos/pactos/identidad-notificaciones-consentimiento-marketing.json")))
                .get("ejemplo");
        var carga = json.readTree(fixtura.resultQuery(
                        """
                        SELECT payload::text FROM identidad.evento_dominio
                         WHERE tipo = 'identidad.consentimiento_marketing_cambiado' AND payload->>'usuarioId' = ?
                        """,
                        persona.usuarioId().toString())
                .fetchOne(0, String.class));
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> ejemplo.fieldNames());
        assertThat(carga.get("otorgado").isBoolean()).isTrue();
    }
}
