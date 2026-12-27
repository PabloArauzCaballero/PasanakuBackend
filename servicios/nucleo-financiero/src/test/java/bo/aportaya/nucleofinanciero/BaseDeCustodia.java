package bo.aportaya.nucleofinanciero;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Armado comun: las cuentas en cero, asientos del dueño por el trigger que mueve el saldo (R-CTB-22), y todo se deshace. */
abstract class BaseDeCustodia extends BaseDeCU24 {

    static final String CONSULTA =
            """
            SELECT faltan, sobran, faltan_con_en_camino, sobran_con_en_camino
              FROM aportes.fn_ops_diferencia_de_custodia()
            """;

    static final String[][] CUENTAS = {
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
        {"1.2.02", "ACTIVO", "DEUDORA"},
        {"4.9.99", "INGRESO", "ACREEDORA"}
    };

    void desdeCero(Consumer<DSLContext> prueba) {
        var fuente = ComoElServicio.dueno();
        var d = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        new TransactionTemplate(new DataSourceTransactionManager(fuente)).executeWithoutResult(t -> {
            t.setRollbackOnly();
            enCero(d, CUENTAS);
            prueba.accept(d);
        });
    }

    static void enCero(DSLContext d, String[][] cuentas) {
        for (String[] c : cuentas) {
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
    }

    static void asiento(DSLContext d, String debe, String haber, String monto) {
        asiento(d, "D " + debe + " " + monto, "H " + haber + " " + monto);
    }

    /** Cada linea: lado, cuenta e importe. */
    static void asiento(DSLContext d, String... lineas) {
        UUID id = UUID.randomUUID();
        d.execute(
                """
                INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                VALUES (?, now(), 'Prueba de alarma', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO')
                """,
                id);
        for (String linea : lineas) {
            String[] l = linea.split(" ");
            boolean alDebe = l[0].equals("D");
            d.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                           (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, id, CAST(? AS numeric), CAST(? AS numeric), 'BOB', 'Prueba de alarma'
                      FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                    """,
                    id,
                    alDebe ? l[2] : "0.00",
                    alDebe ? "0.00" : l[2],
                    l[1]);
        }
    }

    /** Cuantas cuentas ajenas quedaron en negativo, y cuales. */
    static List<Object> enNegativo(DSLContext d) {
        return d.fetchSingle("SELECT en_negativo, cuentas_en_negativo FROM aportes.fn_ops_diferencia_de_custodia()")
                .intoList();
    }

    /** Lo que ve la alarma: faltan, sobran, y lo mismo contando lo que va en camino. */
    static List<Object> alarma(DSLContext d) {
        d.execute("SET LOCAL ROLE rol_alarmas");
        var fila = d.fetchSingle(CONSULTA).intoList();
        d.execute("RESET ROLE");
        return fila;
    }
}
