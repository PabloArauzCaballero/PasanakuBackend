package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F1.L4.M24 · IDCU-DATOS-047 — con el ROL REAL de identidad ({@code svc_identidad}): el intento de validacion de un
 * token es append-only (UPDATE y DELETE rechazados), y un consentimiento solo admite su revocacion, una sola vez; revocado
 * queda sellado y nunca se borra. Datos sinteticos.
 */
class CUSelladoAppendOnlyRolRealTest {

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
    }

    private static <T> T comoServicio(Supplier<T> sentencia) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            // El contexto de sistema que fija Datos.comoSistema: sin el, la politica de fila no deja ver la fila.
            dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
            return sentencia.get();
        });
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  DELETE FROM identidad.intento_validacion_token; DELETE FROM identidad.consentimiento;
                END $$""");
    }

    private UUID sembrarIntento() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  INSERT INTO identidad.intento_validacion_token (id, token_id, fecha_hora, resultado, ip_origen,
                                                                  agente_usuario)
                  VALUES ('%s', gen_random_uuid(), now(), 'CODIGO_INCORRECTO', '203.0.113.7', 'prueba');
                END $$"""
                        .formatted(id));
        return id;
    }

    private UUID sembrarConsentimiento() {
        UUID id = UUID.randomUUID();
        UUID usuario = fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
        dslFixtura.execute(
                """
                INSERT INTO identidad.consentimiento (id, usuario_id, tipo, version_documento, hash_documento, otorgado,
                                                      fecha_hora, ip_origen, agente_usuario)
                VALUES (?, ?, 'TERMINOS', '1', repeat('b', 64), true, now(), '203.0.113.7', 'prueba')
                """,
                id,
                usuario);
        return id;
    }

    @Test
    @DisplayName(
            "Dado el rol svc_identidad · Cuando intenta UPDATE o DELETE sobre un intento de validacion de token · Entonces la base lo rechaza")
    void intentoAppendOnly() {
        UUID id = sembrarIntento();

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE identidad.intento_validacion_token SET resultado = 'VALIDO' WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("DELETE FROM identidad.intento_validacion_token WHERE id = ?", id)))
                .hasMessageContaining("permission denied");
        assertThat(dslFixtura.fetchValue(
                        "SELECT count(*)::int FROM identidad.intento_validacion_token WHERE id = ? AND resultado = 'CODIGO_INCORRECTO'",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un consentimiento otorgado · Cuando el servicio intenta cambiar otra columna, o borrarlo · Entonces la base lo rechaza; revocarlo pasa una sola vez")
    void consentimientoSoloSeRevoca() {
        UUID id = sembrarConsentimiento();

        assertThatThrownBy(() -> comoServicio(
                        () -> dsl.execute("UPDATE identidad.consentimiento SET otorgado = false WHERE id = ?", id)))
                .hasMessageContaining("R-AUD-16");
        assertThatThrownBy(
                        () -> comoServicio(() -> dsl.execute("DELETE FROM identidad.consentimiento WHERE id = ?", id)))
                .hasMessageContaining("permission denied");

        comoServicio(() -> dsl.execute("UPDATE identidad.consentimiento SET revocado_en = now() WHERE id = ?", id));

        assertThatThrownBy(() -> comoServicio(() -> dsl.execute(
                        "UPDATE identidad.consentimiento SET revocado_en = now() + interval '1 day' WHERE id = ?", id)))
                .hasMessageContaining("R-AUD-16");
        assertThat(dslFixtura.fetchValue(
                        "SELECT count(*)::int FROM identidad.consentimiento WHERE id = ? AND revocado_en IS NOT NULL",
                        id))
                .isEqualTo(1);
    }
}
