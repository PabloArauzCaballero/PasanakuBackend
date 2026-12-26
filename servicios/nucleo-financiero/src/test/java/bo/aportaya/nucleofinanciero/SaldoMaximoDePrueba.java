package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.QuienPuedeRecibir;
import bo.aportaya.nucleofinanciero.aplicacion.SaldoMaximoDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RechazoDeRecepcionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import org.jooq.DSLContext;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saldos maximos de billetera de las pruebas. TODOS son SINTETICOS (decision C de Pablo, 2026-12-10): el valor real lo
 * da Pablo y todavia no lo dio (regla 97.5.4); ninguno es un parametro financiero ni se copia a un entorno.
 */
final class SaldoMaximoDePrueba {

    /** Tan alto que ninguna prueba que no sea la del tope lo roza. */
    static final SaldoMaximoDeBilletera GENEROSO = fijo("1000000.00", "150000.00");

    private SaldoMaximoDePrueba() {}

    /** Ese maximo en bolivianos y en dolares, sea cual sea el nivel: para lo que no prueba el catalogo. */
    static SaldoMaximoDeBilletera fijo(String bob, String usd) {
        return new SaldoMaximoDeBilletera(
                bob, usd, new LimiteRepositorio(), new OrdenRecargaRepositorio(), Reloj.delSistema()) {
            @Override
            protected Optional<Dinero> delNivel(DSLContext dsl, Cuenta cuenta) {
                return Optional.of(delServicio(cuenta.moneda()));
            }
        };
    }

    /** El de produccion: el del nivel sale del catalogo. */
    static SaldoMaximoDeBilletera porNivel() {
        return porNivel(Reloj.delSistema());
    }

    private static SaldoMaximoDeBilletera porNivel(Reloj reloj) {
        return new SaldoMaximoDeBilletera(
                "1000000.00", "150000.00", new LimiteRepositorio(), new OrdenRecargaRepositorio(), reloj);
    }

    /** Quien puede recibir con ese saldo maximo: tres rechazos en una hora y se corta. */
    static QuienPuedeRecibir recepcion(SaldoMaximoDeBilletera saldoMaximo, Reloj reloj) {
        return recepcion(saldoMaximo, BaseDeBilletera.dsl, BaseDeBilletera.transaccion, reloj);
    }

    private static QuienPuedeRecibir recepcion(
            SaldoMaximoDeBilletera saldoMaximo, DSLContext dsl, TransactionTemplate transaccion, Reloj reloj) {
        return new QuienPuedeRecibir(
                saldoMaximo,
                new RechazoDeRecepcionRepositorio(),
                new Datos(dsl),
                transaccion.getTransactionManager(),
                3,
                java.time.Duration.ofHours(1),
                reloj);
    }

    /** La transferencia de {@link BaseDeBilletera} con el maximo del catalogo. */
    static CU12TransferirSaldo transferenciaPorNivel(DSLContext dsl, TransactionTemplate transaccion, Reloj reloj) {
        return new CU12TransferirSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new TransferenciaRepositorio(),
                new LibroDeBilletera(),
                BaseDeBilletera.limitesCU,
                recepcion(porNivel(reloj), dsl, transaccion, reloj),
                new Outbox("nucleo_financiero"),
                reloj);
    }

    /** El caso de uso de recarga de {@link BaseDeBilletera} con ese saldo maximo (para probar el tope). */
    static CU10RecargarSaldo recargaCon(SaldoMaximoDeBilletera saldoMaximo) {
        return new CU10RecargarSaldo(
                new Datos(BaseDeBilletera.dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRecargaRepositorio(),
                new LibroDeBilletera(),
                FixturaDeEspejo.actual().asiento(),
                BaseDeBilletera.limitesCU,
                saldoMaximo,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                java.time.Duration.ofMinutes(30),
                BaseDeBilletera.puente);
    }
}
