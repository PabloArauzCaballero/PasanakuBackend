package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lo que lee la alarma de custodia: en cuantas monedas falta o sobra. Cada prueba parte de esas cuentas en cero y se deshace:
 * la base se comparte. Los asientos los escribe el dueño, y pasan por el trigger que mueve el saldo (R-CTB-22).
 */
class CU24DiferenciaDeCustodiaTest extends BaseDeCU24 {

    private static final String CONSULTA =
            """
            SELECT faltan, sobran, faltan_con_en_camino, sobran_con_en_camino
              FROM aportes.fn_ops_diferencia_de_custodia()
            """;

    private static final String[][] CUENTAS = {
        {"1.1.01", "ACTIVO", "DEUDORA"},
        {"1.1.02", "ACTIVO", "DEUDORA"},
        {"2.1.01", "PASIVO", "ACREEDORA"},
        {"2.1.02", "PASIVO", "ACREEDORA"},
        {"2.1.03", "PASIVO", "ACREEDORA"},
        {"2.1.04", "PASIVO", "ACREEDORA"},
        {"2.3.02", "PASIVO", "ACREEDORA"},
        {"4.1.01", "INGRESO", "ACREEDORA"},
        {"4.1.02", "INGRESO", "ACREEDORA"},
        {"2.2.01", "PASIVO", "ACREEDORA"},
        {"2.2.02", "PASIVO", "ACREEDORA"},
        {"1.2.01", "ACTIVO", "DEUDORA"},
        {"4.9.99", "INGRESO", "ACREEDORA"}
    };

    private void desdeCero(Consumer<DSLContext> prueba) {
        var fuente = ComoElServicio.dueno();
        var d = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        new TransactionTemplate(new DataSourceTransactionManager(fuente)).executeWithoutResult(t -> {
            t.setRollbackOnly();
            for (String[] c : CUENTAS) {
                d.execute(
                        """
                        INSERT INTO nucleo_financiero.cuenta_contable
                               (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                        VALUES (gen_random_uuid(), ?, 'Prueba de alarma', ?, ?, 'BOB', 1, true, 0)
                        ON CONFLICT (codigo) DO UPDATE SET saldo = 0
                        """,
                        c[0],
                        c[1],
                        c[2]);
            }
            prueba.accept(d);
        });
    }

    private static void asiento(DSLContext d, String debe, String haber, String monto) {
        UUID id = UUID.randomUUID();
        d.execute(
                """
                INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                VALUES (?, now(), 'Prueba de alarma', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO')
                """,
                id);
        for (String[] l : new String[][] {{debe, monto, "0.00"}, {haber, "0.00", monto}}) {
            d.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                           (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, id, CAST(? AS numeric), CAST(? AS numeric), 'BOB', 'Prueba de alarma'
                      FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                    """,
                    id,
                    l[1],
                    l[2],
                    l[0]);
        }
    }

    /** Lo que ve la alarma: faltan, sobran, y lo mismo contando lo que va en camino. */
    private static List<Object> alarma(DSLContext d) {
        d.execute("SET LOCAL ROLE rol_alarmas");
        var fila = d.fetchSingle(CONSULTA).intoList();
        d.execute("RESET ROLE");
        return fila;
    }

    @Test
    @DisplayName("cuadre: sin diferencia no avisa, y comprar, entregar o retirar no la crean")
    void cuadra() {
        desdeCero(d -> {
            assertThat(alarma(d)).as("sin movimientos").containsExactly(0, 0, 0, 0);
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "2.1.02", "400.00");
            asiento(d, "2.1.01", "2.3.02", "300.00");
            asiento(d, "2.1.02", "1.1.01", "400.00");
            assertThat(alarma(d)).containsExactly(0, 0, 0, 0);
        });
    }

    @Test
    @DisplayName("cuadre: dice si falta o si sobra, por un centavo, y distingue lo que va en camino")
    void faltaSobraYEnCamino() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "1.1.02", "2.1.03", "50.00");
            assertThat(alarma(d)).as("lo del fondo va en camino").containsExactly(1, 0, 0, 0);

            asiento(d, "4.9.99", "1.1.01", "0.01");
            assertThat(alarma(d)).as("falta un centavo").containsExactly(1, 0, 1, 0);

            asiento(d, "1.1.01", "4.9.99", "50.02");
            assertThat(alarma(d)).as("sobra un centavo contando el camino").containsExactly(0, 1, 0, 1);
        });
    }

    @Test
    @DisplayName("cuadre: una comisión de 100 en custodia no avisa, y no tapa un faltante de 60")
    void laComisionNoTapaUnFaltante() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "4.1.01", "87.00");
            asiento(d, "2.1.01", "2.2.01", "13.00");
            assertThat(alarma(d)).as("lo cobrado sigue en custodia").containsExactly(0, 0, 0, 0);

            asiento(d, "4.9.99", "1.1.01", "60.00");
            assertThat(alarma(d))
                    .as("alcanza para los clientes, pero faltan 60")
                    .containsExactly(1, 0, 1, 0);
        });
    }

    @Test
    @DisplayName("cuadre: una comisión devengada no se espera en custodia hasta que se cobra")
    void devengadaSinCobrar() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "1.2.01", "4.1.01", "100.00");
            assertThat(alarma(d)).as("devengada").containsExactly(0, 0, 0, 0);

            asiento(d, "2.1.01", "1.2.01", "100.00");
            assertThat(alarma(d)).as("cobrada").containsExactly(0, 0, 0, 0);
        });
    }

    @Test
    @DisplayName("cuadre: lo que sale por una cuenta sin clasificar queda sin explicar")
    void cuentaSinClasificar() {
        desdeCero(d -> {
            asiento(d, "1.1.01", "2.1.01", "1000.00");
            asiento(d, "2.1.01", "4.9.99", "10.00");
            assertThat(alarma(d)).containsExactly(0, 1, 0, 1);
        });
    }

    @Test
    @DisplayName("rechaza a quien no es la alarma, y la alarma no puede leer las cuentas")
    void soloLaAlarma() {
        assertThatThrownBy(() -> DSL.using(ComoElServicio.conRol("svc_nucleo_financiero"), SQLDialect.POSTGRES)
                        .fetch(CONSULTA))
                .hasMessageContaining("permission denied for function");
        assertThatThrownBy(() -> desdeCero(d -> {
                    d.execute("SET LOCAL ROLE rol_alarmas");
                    d.fetch("SELECT saldo FROM nucleo_financiero.cuenta_contable");
                }))
                .hasMessageContaining("permission denied");
    }
}
