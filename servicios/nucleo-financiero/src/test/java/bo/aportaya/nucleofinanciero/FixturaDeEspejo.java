package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AsientoDeTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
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
        String codigoSaldoUsuarios) {

    private static FixturaDeEspejo actual;

    /** La de esta corrida: la arma {@code BaseDeBilletera} una sola vez. */
    static FixturaDeEspejo actual() {
        return actual;
    }

    static FixturaDeEspejo armar(DSLContext dsl, FixturaDeNucleoFinanciero contable, UUID puente) {
        String sufijo = puente.toString().substring(0, 8);
        String custodia = "RC-1-" + sufijo;
        String saldos = "RC-2-" + sufijo;
        UUID cuentaCustodia = contable.cuentaDeMovimiento(custodia, "ACTIVO", "DEUDORA");
        contable.cuentaDeMovimiento(saldos, "PASIVO", "ACREEDORA");
        contable.cuentaDeMovimiento("RC-3-" + sufijo, "PASIVO", "ACREEDORA");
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
                (logica, moneda) -> "SALDO_USUARIOS".equals(logica) && moneda == Moneda.BOB
                        ? Optional.of(saldos)
                        : Optional.empty());
        var salida = new bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeSalida(
                cu24,
                new CuentaBilleteraRepositorio(),
                new CuentaContableRepositorio(),
                (logica, moneda) -> "SALDO_USUARIOS".equals(logica) && moneda == Moneda.BOB
                        ? Optional.of(saldos)
                        : Optional.empty());
        actual = new FixturaDeEspejo(cu24, asiento, salida, custodia, saldos);
        return actual;
    }

    /** CU-12 · el asiento de la transferencia. El grupo tiene su propia cuenta del plan, como 2.1.02 en la semilla. */
    AsientoDeTransferencia transferencia() {
        return new AsientoDeTransferencia(
                cu24,
                new TransferenciaRepositorio(),
                new CuentaBilleteraRepositorio(),
                new CuentaContableRepositorio(),
                (logica, moneda) -> moneda != Moneda.BOB
                        ? Optional.empty()
                        : Optional.ofNullable(
                                "SALDO_USUARIOS".equals(logica)
                                        ? codigoSaldoUsuarios
                                        : "SALDO_GRUPOS".equals(logica) ? codigoSaldoGrupos() : null));
    }

    String codigoSaldoGrupos() {
        return codigoSaldoUsuarios.replace("RC-2-", "RC-3-");
    }
}
