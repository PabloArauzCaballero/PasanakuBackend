package bo.aportaya.plataforma.datos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.OffsetDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D9 contra PostgreSQL real y con el rol del servicio: el rastro de una lectura ajena lo escribe el operador
 * privilegiado, el participante comun NO puede fabricarlo, y sin origen o motivo no se escribe nada.
 */
class RastroDeLecturaRepositorioTest {

    private static final UUID OPERADOR = UUID.fromString("00000000-0000-4000-8000-00000000d901");
    private static final UUID AFECTADO = UUID.fromString("00000000-0000-4000-8000-00000000d902");
    private static final UUID AFECTADO_2 = UUID.fromString("00000000-0000-4000-8000-00000000d903");
    private static final UUID AFECTADO_3 = UUID.fromString("00000000-0000-4000-8000-00000000d904");
    private static final String MOTIVO = "CU-TEST: lectura de prueba del rastro";

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static Datos datos;

    @BeforeAll
    static void preparar() {
        var c = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        datos = new Datos(dsl);
        // El rastro tiene clave foranea a usuario: se siembran los actores con el rol dueno (sin RLS).
        int n = 1;
        for (UUID id : new UUID[] {OPERADOR, AFECTADO, AFECTADO_2, AFECTADO_3}) {
            DSL.using(c.getJdbcUrl(), c.getUsername(), c.getPassword())
                    .execute(
                            """
                            INSERT INTO identidad.usuario
                                (id, codigo_publico, nombres, apellidos, telefono_e164,
                                 fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                            VALUES (?, ?, 'Prueba', 'Sintetica', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO',
                                    'es', 'America/La_Paz', now())
                            ON CONFLICT (id) DO NOTHING
                            """,
                            id,
                            "AY-RAS-00" + n,
                            "+5917000090" + n);
            n++;
        }
    }

    private static int filas(UUID afectado) {
        return DSL.using(
                        BaseDePrueba.contenedor().getJdbcUrl(),
                        BaseDePrueba.contenedor().getUsername(),
                        BaseDePrueba.contenedor().getPassword())
                .fetchCount(
                        DSL.table(DSL.name("comun", "registro_acceso_datos")),
                        DSL.field(DSL.name("usuario_afectado_id"), UUID.class).eq(afectado));
    }

    private static ContextoSesion operador() {
        return new ContextoSesion(OPERADOR, "BACKOFFICE", new Traza("t-rastro"), null);
    }

    @Test
    @DisplayName("correcto: el operador privilegiado deja una fila por persona afectada")
    void correcto() {
        UUID afectado = AFECTADO;
        transaccion.executeWithoutResult(e -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            datos.conContexto(operador(), d -> {
                RastroDeLectura.registrar(
                        d, OPERADOR, afectado, "FICHA_PARTICIPANTE", MOTIVO, "10.0.0.7", OffsetDateTime.now());
                return null;
            });
        });
        assertThat(filas(afectado)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: sin origen o con motivo corto no se escribe nada y la lectura falla cerrada")
    void limite() {
        UUID afectado = AFECTADO_2;
        for (String[] caso :
                new String[][] {{null, MOTIVO}, {"  ", MOTIVO}, {"10.0.0.7", "corto"}, {"10.0.0.7", null}}) {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(e -> {
                        dsl.execute("SET LOCAL ROLE svc_garantia");
                        datos.conContexto(operador(), d -> {
                            RastroDeLectura.registrar(
                                    d,
                                    OPERADOR,
                                    afectado,
                                    "FICHA_PARTICIPANTE",
                                    caso[1],
                                    caso[0],
                                    OffsetDateTime.now());
                            return null;
                        });
                    }))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(filas(afectado)).isZero();
    }

    @Test
    @DisplayName("invalido: un participante comun no puede escribir el rastro de la lectura de otra persona")
    void invalido() {
        UUID afectado = AFECTADO_3;
        assertThatThrownBy(() -> transaccion.executeWithoutResult(e -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    datos.conContexto(ContextoSesion.de(OPERADOR, "participante", new Traza("t-p")), d -> {
                        RastroDeLectura.registrar(
                                d, OPERADOR, afectado, "FICHA_PARTICIPANTE", MOTIVO, "10.0.0.7", OffsetDateTime.now());
                        return null;
                    });
                }))
                .hasMessageContaining("row-level security");
        assertThat(filas(afectado)).isZero();
    }
}
