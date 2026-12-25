package bo.aportaya.identidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.Aplicacion;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** R-SEG-21 · identidad dice al arrancar que la base no podria asignar roles, en vez de fallar en cada alta. */
class ArranqueControlDeAccesosTest {

    private static final String CONTROL = "identidad.fn_seg_asignacion_sin_conflicto()";

    /** Lo que el proceso necesita para levantar; los valores son sinteticos, como en {@code ArranqueTest}. */
    private static final String[] ENTORNO = {
        "server.port=0",
        "spring.kafka.bootstrap-servers=localhost:9092",
        "aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
        "SEGURIDAD_PIMIENTA=pimienta-de-prueba",
        "aportaya.entorno.descartable=true",
        "INVITACIONES_CLAVE=invitaciones-sinteticas-de-prueba-0000000000",
        "MFA_LLAVES=1:llave-sintetica-de-prueba-de-32-caracteres-o-mas",
        "MFA_LLAVE_VIGENTE=1",
        "IDENTIDAD_STEP_UP_V1_HASTA=2026-12-15T00:00:00Z",
        "ARCHIVOS_URL=http://archivos-de-prueba:9000",
        "ARCHIVOS_USUARIO=prueba",
        "ARCHIVOS_CLAVE=prueba"
    };

    @Test
    @DisplayName("Dada la base de la casa · Cuando identidad la mira con su rol real · Entonces no encuentra problemas")
    void conLaBaseSana() throws SQLException {
        conLaBase(dsl -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            assertThat(ControlDeAccesosAlArrancar.problemas(dsl)).isEmpty();
        });
    }

    @Test
    @DisplayName("Dado un control apagado · Cuando identidad mira la base · Entonces dice cual no esta activo")
    void conElControlApagado() throws SQLException {
        conLaBase(dsl -> {
            String disparador = texto(
                    dsl,
                    "SELECT tgname::text FROM pg_trigger WHERE tgfoid = 'identidad.fn_seg_permiso_de_rol_sin_conflicto'::regproc");
            dsl.execute("ALTER TABLE identidad.rol_permiso DISABLE TRIGGER " + disparador);
            dsl.execute("SET LOCAL ROLE svc_identidad");
            assertThat(ControlDeAccesosAlArrancar.problemas(dsl))
                    .singleElement()
                    .asString()
                    .contains("fn_seg_permiso_de_rol_sin_conflicto", "no esta activo");
        });
    }

    @Test
    @DisplayName("Dada una base que no responde · Cuando se comprueba · Entonces el arranque sigue: no se afirma nada")
    void sinBase() {
        String[] argumentos = argumentos(
                "jdbc:postgresql://127.0.0.1:1/nadie",
                "nadie",
                "nadie",
                "spring.datasource.hikari.connection-timeout=1000");
        try (var contexto = new SpringApplicationBuilder(Aplicacion.class).run(argumentos)) {
            assertThat(contexto.isActive()).isTrue();
        }
    }

    @Test
    @DisplayName(
            "Dado un control cuyo dueno no ve todas las filas · Cuando arranca el proceso real · Entonces no levanta y nombra al dueno")
    void elProcesoNoLevanta() throws SQLException {
        String duenio = administrar(
                dsl -> texto(
                        dsl,
                        "SELECT proowner::regrole::text FROM pg_proc WHERE oid = 'identidad.fn_seg_asignacion_sin_conflicto'::regproc"));
        administrar(dsl -> {
            dsl.execute("CREATE ROLE e13_duenio_del_arranque NOSUPERUSER NOBYPASSRLS");
            dsl.execute("GRANT USAGE, CREATE ON SCHEMA identidad TO e13_duenio_del_arranque");
            return dsl.execute("ALTER FUNCTION " + CONTROL + " OWNER TO e13_duenio_del_arranque");
        });
        try {
            var base = BaseDePrueba.contenedor();
            String[] argumentos = argumentos(base.getJdbcUrl(), base.getUsername(), base.getPassword());
            assertThatThrownBy(() -> new SpringApplicationBuilder(Aplicacion.class)
                            .run(argumentos)
                            .close())
                    .hasStackTraceContaining("R-SEG-21")
                    .hasStackTraceContaining("e13_duenio_del_arranque necesita BYPASSRLS");
        } finally {
            administrar(dsl -> {
                dsl.execute("ALTER FUNCTION " + CONTROL + " OWNER TO " + duenio);
                dsl.execute("DROP OWNED BY e13_duenio_del_arranque");
                return dsl.execute("DROP ROLE e13_duenio_del_arranque");
            });
        }
    }

    private static String[] argumentos(String url, String usuario, String clave, String... otros) {
        Stream<String> base = Stream.of(
                "spring.datasource.url=" + url,
                "spring.datasource.username=" + usuario,
                "spring.datasource.password=" + clave);
        return Stream.of(Stream.of(ENTORNO), base, Stream.of(otros))
                .flatMap(valores -> valores)
                .map(valor -> "--" + valor)
                .toArray(String[]::new);
    }

    private interface Mirada {
        void en(DSLContext dsl);
    }

    private interface Cambio<T> {
        T en(DSLContext dsl);
    }

    /** Todo lo que cambie se deshace: la base de prueba la comparten las demas clases. */
    private static void conLaBase(Mirada mirada) throws SQLException {
        try (Connection conexion = conexion()) {
            conexion.setAutoCommit(false);
            try {
                mirada.en(DSL.using(conexion, SQLDialect.POSTGRES));
            } finally {
                conexion.rollback();
            }
        }
    }

    private static <T> T administrar(Cambio<T> cambio) throws SQLException {
        try (Connection conexion = conexion()) {
            return cambio.en(DSL.using(conexion, SQLDialect.POSTGRES));
        }
    }

    private static String texto(DSLContext dsl, String consulta) {
        return dsl.fetchSingle(consulta).get(0, String.class);
    }

    private static Connection conexion() throws SQLException {
        var base = BaseDePrueba.contenedor();
        return DriverManager.getConnection(base.getJdbcUrl(), base.getUsername(), base.getPassword());
    }
}
