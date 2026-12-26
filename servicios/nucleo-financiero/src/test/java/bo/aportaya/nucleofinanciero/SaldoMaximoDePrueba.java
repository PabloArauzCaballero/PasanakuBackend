package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.AbonoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.SaldoMaximoDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;

/**
 * Saldos maximos de billetera de las pruebas. TODOS son SINTETICOS (decision C de Pablo, 2026-12-10): el valor real lo
 * da Pablo y todavia no lo dio (regla 97.5.4); ninguno es un parametro financiero ni se copia a un entorno.
 */
final class SaldoMaximoDePrueba {

    /** Tan alto que ninguna prueba que no sea la del tope lo roza. */
    static final SaldoMaximoDeBilletera GENEROSO = new SaldoMaximoDeBilletera("1000000.00", "150000.00");

    private SaldoMaximoDePrueba() {}

    /** El caso de uso de recarga de {@link BaseDeBilletera} con ese saldo maximo (para probar el tope). */
    static CU10RecargarSaldo recargaCon(SaldoMaximoDeBilletera saldoMaximo) {
        return new CU10RecargarSaldo(
                new Datos(BaseDeBilletera.dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRecargaRepositorio(),
                abono(),
                BaseDeBilletera.limitesCU,
                saldoMaximo,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                java.time.Duration.ofMinutes(30));
    }

    static AbonoDeRecarga abono() {
        return new AbonoDeRecarga(
                new LibroDeBilletera(),
                FixturaDeEspejo.actual().asiento(),
                BaseDeBilletera.limitesCU,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                BaseDeBilletera.puente);
    }
}
