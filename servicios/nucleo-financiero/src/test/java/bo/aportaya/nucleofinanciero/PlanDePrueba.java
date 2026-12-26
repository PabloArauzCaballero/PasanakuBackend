package bo.aportaya.nucleofinanciero;

import org.jooq.DSLContext;

/** SINTETICO · las cuentas del plan que las billeteras de sistema tienen que declarar para que su operacion se asiente. */
public final class PlanDePrueba {

    private PlanDePrueba() {}

    /** Como en la semilla: la obligacion con aliados declara 2.3.02, y la de cada negocio la hereda. */
    public static void deAliados(DSLContext dsl) {
        declarar(dsl, "2.3.02", "Cuentas por pagar — socios comerciales", "OBLIGACION_ALIADOS");
        declarar(dsl, "2.3.02", "Cuentas por pagar — socios comerciales", "SOCIO_COMERCIAL");
    }

    /** En la semilla NO esta: la tiene que definir Contabilidad, y sin ella ni se invierte ni se rescata. */
    public static void deInversiones(DSLContext dsl) {
        declarar(dsl, "T270-INV", "Cuenta sintetica de prueba", "CUSTODIA_INVERSION");
    }

    private static void declarar(DSLContext dsl, String codigo, String nombre, String tipoDeBilletera) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_contable
                    (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                VALUES (gen_random_uuid(), ?, ?, 'PASIVO', 'ACREEDORA', 'BOB', 3, true, 0)
                ON CONFLICT (codigo) DO NOTHING
                """,
                codigo,
                nombre);
        dsl.execute(
                """
                UPDATE nucleo_financiero.cuenta_billetera
                   SET cuenta_contable_id = (SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?)
                 WHERE tipo = ? AND moneda = 'BOB' AND cuenta_contable_id IS NULL
                """,
                codigo,
                tipoDeBilletera);
    }
}
