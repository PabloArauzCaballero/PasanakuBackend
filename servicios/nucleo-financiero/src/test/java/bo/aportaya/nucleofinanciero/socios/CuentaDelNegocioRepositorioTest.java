package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Hallazgo H2 de la revision R0 de #636 · R-BIL-35 en una base EXISTENTE: la Ola 1 creo
 * {@code uq_instrumento_fondeo_usuario_id_hash_identificador} sin {@code NULLS NOT DISTINCT}, y con ese indice dos
 * socios (usuario_id NULL) registraban la misma cuenta. La secuencia de R0-620: base con el indice de la Ola 1 → se
 * vuelve a aplicar {@code sql/30_indices/10_billetera_custodia.sql} (lo que corre {@code aplicar.sql} en TEST) → el
 * {@code ON CONFLICT (usuario_id, hash_identificador)} del repositorio infiere el indice nuevo: el otro socio recibe 409
 * AP-CU11-04 (no un 23505 crudo) y el mismo socio puede volver a registrar su cuenta. Numeros SINTETICOS.
 */
class CuentaDelNegocioRepositorioTest extends BaseDeRetiroDeSocio {

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("sql/30_indices/10_billetera_custodia.sql"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro sql/30_indices/10_billetera_custodia.sql");
        }
        return p;
    }

    /** Lo que corre {@code aplicar.sql} sobre la base: los indices de billetera y custodia, idempotentes. */
    private void aplicarIndices() throws IOException {
        String ddl =
                Files.readString(raiz().resolve("sql/30_indices/10_billetera_custodia.sql"), StandardCharsets.UTF_8);
        dslFixtura.connection(c -> {
            try (var sentencia = c.createStatement()) {
                sentencia.execute(ddl);
            }
        });
    }

    /** FIXTURA: el indice como lo dejo la Ola 1 (sin NULLS NOT DISTINCT). */
    private void indiceDeLaOla1() {
        dslFixtura.execute(
                "DROP INDEX IF EXISTS nucleo_financiero.uq_instrumento_fondeo_usuario_id_hash_identificador");
        dslFixtura.execute(
                """
                CREATE UNIQUE INDEX uq_instrumento_fondeo_usuario_id_hash_identificador
                  ON nucleo_financiero.instrumento_fondeo (usuario_id, hash_identificador)
                """);
    }

    private boolean nullsNotDistinct() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT i.indnullsnotdistinct FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
                        JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'nucleo_financiero'
                        AND c.relname = 'uq_instrumento_fondeo_usuario_id_hash_identificador'
                        """)
                .get(0, Boolean.class);
    }

    /** El indice vuelve a quedar como lo deja aplicar.sql, pase lo que pase en la prueba. */
    @AfterEach
    void restaurarIndice() throws IOException {
        aplicarIndices();
    }

    @Test
    @DisplayName("R-BIL-35 en base existente: indice de la Ola 1 + aplicar.sql → otro socio 409 AP-CU11-04; el mismo"
            + " socio re-registra su cuenta")
    void baseExistente() throws IOException {
        indiceDeLaOla1();
        assertThat(nullsNotDistinct()).as("fixtura: el indice de la Ola 1").isFalse();

        aplicarIndices();
        assertThat(nullsNotDistinct())
                .as("aplicar.sql rehace el indice con NULLS NOT DISTINCT")
                .isTrue();

        String numero = numeroSintetico();
        var operador = contextoDe(usuario());
        var primera = registrar(socio, numero, operador);
        UUID otroSocio = UUID.randomUUID();
        assertThatThrownBy(() -> registrar(otroSocio, numero, operador))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-04"));
        var otraVez = registrar(socio, numero, operador);

        assertThat(otraVez.id()).isEqualTo(primera.id());
        assertThat(otraVez.estadoVerificacion()).isEqualTo("PENDIENTE");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.instrumento_fondeo WHERE socio_comercial_id = ?",
                        otroSocio))
                .isZero();
    }

    private bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio registrar(
            UUID socioId, String numero, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
        return cuentaCU.registrar(
                socioId,
                new EntradaCuenta("Banco Sintetico", numero, "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                ctx);
    }
}
