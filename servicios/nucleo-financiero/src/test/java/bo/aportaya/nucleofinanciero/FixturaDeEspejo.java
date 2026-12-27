package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AsientoDeTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * El mayor de la recarga (H3.S1.M3) para las pruebas: la puente apunta a una cuenta del plan (como en la semilla, 1.1.01) y
 * SALDO_USUARIOS tiene mapeo en BOB. Los codigos son propios de la corrida porque {@code cuenta_contable.codigo} es unico.
 */
record FixturaDeEspejo(
        CU24RegistrarAsiento cu24,
        AsientoEspejoDeRecarga asiento,
        bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeSalida salida,
        String codigoCustodia,
        String codigoSaldoUsuarios,
        String codigoPorAplicar) {

    private static FixturaDeEspejo actual;

    /** La de esta corrida: la arma {@code BaseDeBilletera} una sola vez. */
    static FixturaDeEspejo actual() {
        return actual;
    }

    static FixturaDeEspejo armar(DSLContext dsl, FixturaDeNucleoFinanciero contable, UUID puente) {
        String sufijo = SufijoUnico.nuevo();
        String custodia = "RC-1-" + sufijo;
        String saldos = "RC-2-" + sufijo;
        UUID cuentaCustodia = contable.cuentaDeMovimiento(custodia, "ACTIVO", "DEUDORA");
        contable.cuentaDeMovimiento(saldos, "PASIVO", "ACREEDORA");
        String porAplicar = "RC-3-" + sufijo;
        contable.cuentaDeMovimiento(porAplicar, "PASIVO", "ACREEDORA");
        contable.cuentaDeMovimiento("RC-5-" + sufijo, "PASIVO", "ACREEDORA");
        dsl.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                cuentaCustodia,
                puente);
        // Como en la semilla (4.1.01): la billetera de ingresos declara su cuenta del plan, o un costo no se asienta.
        UUID ingresos = contable.cuentaDeMovimiento("RC-4-" + sufijo, "INGRESO", "ACREEDORA");
        dsl.execute(
                """
                UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ?
                 WHERE tipo = 'PLATAFORMA_INGRESOS' AND moneda = 'BOB' AND cuenta_contable_id IS NULL
                """,
                ingresos);
        var cu24 = new CU24RegistrarAsiento(
                new CuentaContableRepositorio(),
                new AsientoRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        var asiento = new AsientoEspejoDeRecarga(
                cu24,
                new CuentaBilleteraRepositorio(),
                new CuentaContableRepositorio(),
                (logica, moneda) -> moneda == Moneda.BOB
                        ? Optional.ofNullable(
                                java.util.Map.of("SALDO_USUARIOS", saldos, "PAGOS_POR_APLICAR", porAplicar)
                                        .get(logica))
                        : Optional.empty());
        var salida = new bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeSalida(
                cu24,
                new CuentaBilleteraRepositorio(),
                new CuentaContableRepositorio(),
                (logica, moneda) -> "SALDO_USUARIOS".equals(logica) && moneda == Moneda.BOB
                        ? Optional.of(saldos)
                        : Optional.empty());
        actual = new FixturaDeEspejo(cu24, asiento, salida, custodia, saldos, porAplicar);
        return actual;
    }

    /** CU-12 · el asiento de la transferencia. */
    AsientoDeTransferencia transferencia() {
        return new AsientoDeTransferencia(
                cu24,
                (logica, moneda) -> "SALDO_USUARIOS".equals(logica) && moneda == Moneda.BOB
                        ? Optional.of(codigoSaldoUsuarios)
                        : Optional.empty());
    }
}
