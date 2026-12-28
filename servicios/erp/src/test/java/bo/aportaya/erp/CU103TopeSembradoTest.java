package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · el tope que la base trae cargado: desde Bs 10.000 inclusive. Se prueba con el archivo de la semilla. */
class CU103TopeSembradoTest extends EscenarioDeCompraGrande {

    @Override
    @BeforeEach
    void topeDeCincoMil() {
        super.topeDeCincoMil();
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("DELETE FROM erp.tope_de_compra");
        });
        sembrar();
    }

    @Test
    @DisplayName(
            "Dado el tope que la base trae cargado · Cuando se aprueba una compra de 9.999,99 y otra de 10.000,00 ·"
                    + " Entonces la primera queda aprobada y la segunda espera a Dirección")
    void desdeDiezMil() {
        UUID justo = cargada("10000.00");
        assertThat(primera(justo)).isTrue();
        anular(bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo.FACTURA, justo);
        assertThat(primera(cargada("9999.99"))).isFalse();
    }

    @Test
    @DisplayName("Dado el tope que la base trae cargado y ya confirmado otro por dos personas · Cuando se vuelve a"
            + " sembrar la base · Entonces sigue rigiendo el que confirmaron")
    void noPisa() {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    """
                    WITH t AS (
                      INSERT INTO erp.tope_de_compra (monto, moneda, vigente_desde, motivo, propuesto_por, propuesto_en)
                      VALUES (20000, 'BOB', DATE '2000-01-01', 'Cambio de prueba', gen_random_uuid(), now())
                      RETURNING id)
                    INSERT INTO erp.resolucion_de_tope (tope_de_compra_id, resultado, resuelto_por, resuelto_en)
                    SELECT id, 'CONFIRMADO', gen_random_uuid(), TIMESTAMPTZ '2000-01-01 00:00:00-04' FROM t
                    """);
        });
        sembrar();
        assertThat(contar("SELECT count(*)::int FROM erp.tope_de_compra")).isEqualTo(2);
        assertThat(primera(cargada("10000.00"))).isFalse();
    }

    private void sembrar() {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("sql/60_semillas"))) {
            dir = dir.getParent();
        }
        try {
            String semilla = Files.readString(dir.resolve("sql/60_semillas/38-tope-de-compra.sql"));
            transaccionDelDueno.executeWithoutResult(t -> dslFixtura.execute(semilla));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
