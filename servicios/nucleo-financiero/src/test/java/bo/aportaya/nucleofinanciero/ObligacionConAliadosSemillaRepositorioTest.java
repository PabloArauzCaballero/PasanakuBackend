package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MKT Ola 2 · L2: la cuenta 2.3.02 «Cuentas por pagar — socios comerciales» (decision de Pablo, 2026-12-06) que siembra
 * {@code infra/seeders/minimos/01-plan-de-cuentas.json}, la billetera de sistema OBLIGACION_ALIADOS que la declara
 * ({@code 22-cuentas-de-sistema.json}) y la herencia de la cuenta SOCIO_COMERCIAL que abre CU-13. Se aplica el SQL generado
 * de verdad sobre PostgreSQL dentro de una transaccion que se revierte. No es una clase de caso de uso: no tiene criterio
 * de la boveda propio (el nombre cae en el corredor de integracion: \*RepositorioTest).
 */
class ObligacionConAliadosSemillaRepositorioTest extends BaseDeCU24 {

    private static String sql(String archivo) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("sql/60_semillas"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro la raiz del repositorio (sql/60_semillas)");
        }
        return Files.readString(p.resolve("sql/60_semillas").resolve(archivo), StandardCharsets.UTF_8);
    }

    private void sembrar() throws IOException {
        String plan = sql("01-plan-de-cuentas.sql");
        String sistema = sql("22-cuentas-de-sistema.sql");
        dsl.connection(c -> {
            try (var st = c.createStatement()) {
                st.execute(plan);
                st.execute(sistema);
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Test
    @DisplayName(
            "La semilla declara 2.3.02 (PASIVO, ACREEDORA, hija de 2.3) en la obligacion con aliados y la cuenta SOCIO_COMERCIAL que abre CU-13 la hereda")
    void laCuentaDelSocioHeredaLa2302() {
        transaccion.executeWithoutResult(t -> {
            try {
                // Otras clases de esta base compartida pudieron dejar una obligacion con aliados sin cuenta del plan (y
                // con
                // saldo): se la cierra DENTRO de esta transaccion, que se revierte, para que la semilla sea la unica
                // activa.
                dsl.execute(
                        """
                        UPDATE nucleo_financiero.cuenta_billetera SET saldo_disponible = 0, estado = 'CERRADA'
                         WHERE tipo = 'OBLIGACION_ALIADOS' AND moneda = 'BOB' AND estado <> 'CERRADA'
                        """);
                // Lo mismo con la 2.3.02 suelta, sin madre, que deja BaseDeMayorDelSocio si corre antes: con ella
                // puesta la
                // semilla no inserta la suya. Se la crea siempre, para que el resultado no dependa del orden de las
                // clases.
                dsl.execute(
                        """
                        INSERT INTO nucleo_financiero.cuenta_contable
                          (codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                        VALUES ('2.3.02', 'Suelta', 'PASIVO', 'ACREEDORA', 'BOB', 3, true, 0) ON CONFLICT (codigo) DO NOTHING
                        """);
                dsl.execute(
                        "UPDATE nucleo_financiero.cuenta_contable SET codigo = '2.3.02.SUELTA' WHERE codigo = '2.3.02' AND cuenta_padre_id IS NULL");
                sembrar();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            var cuenta = dsl.fetchOne(
                    """
                    SELECT c.codigo, c.tipo, c.naturaleza, c.es_cuenta_de_movimiento, p.codigo
                      FROM nucleo_financiero.cuenta_contable c
                      JOIN nucleo_financiero.cuenta_contable p ON p.id = c.cuenta_padre_id
                     WHERE c.codigo = '2.3.02'
                    """);
            assertThat(cuenta).as("cuenta 2.3.02 sembrada con su padre").isNotNull();
            assertThat(cuenta.get(1, String.class)).isEqualTo("PASIVO");
            assertThat(cuenta.get(2, String.class)).isEqualTo("ACREEDORA");
            assertThat(cuenta.get(3, Boolean.class)).isTrue();
            assertThat(cuenta.get(4, String.class)).isEqualTo("2.3");

            var cuentas = new CuentaBilleteraRepositorio();
            UUID obligacion = new CuentasDeSistemaRepositorio()
                    .obligacionConAliados(dsl, Moneda.BOB)
                    .orElseThrow();
            UUID delSocio = cuentas.deSocioAbriendoSiFalta(
                    dsl,
                    UUID.randomUUID(),
                    Moneda.BOB,
                    Optional.empty(),
                    cuentas.cuentaContableDe(dsl, obligacion),
                    OffsetDateTime.now());
            String heredada = dsl.fetchOne(
                            """
                            SELECT cc.codigo FROM nucleo_financiero.cuenta_billetera c
                              JOIN nucleo_financiero.cuenta_contable cc ON cc.id = c.cuenta_contable_id
                             WHERE c.id = ?
                            """,
                            delSocio)
                    .get(0, String.class);
            assertThat(heredada).isEqualTo("2.3.02");
            System.out.println("HERENCIA | SOCIO_COMERCIAL abierta como CU-13 -> cuenta del plan " + heredada);
            t.setRollbackOnly();
        });
    }
}
