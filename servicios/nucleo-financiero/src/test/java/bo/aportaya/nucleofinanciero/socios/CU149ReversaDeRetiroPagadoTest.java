package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CargoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ContraAsientoDelReverso;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Regla 91.6.4 sobre el retiro del socio: el caso de reversa de un retiro YA PAGADO, con el CU-14 real (cuatro ojos:
 * pide una persona, autoriza otra). El libro es append-only: el reverso no borra nada, escribe el espejo de cada
 * movimiento y el saldo del socio vuelve entero. Lo que NO hay para un retiro es contra-asiento en el MAYOR contable:
 * la transaccion del retiro no enlaza asiento ({@code asiento_contable_id} NULL), asi que el reverso no genera uno
 * (ver el REPORTE, decision pendiente de contabilidad).
 */
class CU149ReversaDeRetiroPagadoTest extends BaseDeRetiroDeSocio {

    @Test
    @DisplayName("compensa un retiro ya pagado con el espejo de cada movimiento y el saldo del socio vuelve entero")
    void reversaDeUnRetiroPagado() {
        cuentaLista();
        var r = retirar("300.00", UUID.randomUUID().toString());
        UUID orden = r.salida().ordenRetiroId();
        EnCaminoAlBanco.dejar(dslFixtura, orden);
        var pago = transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema));
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("700.00");

        var reversoCU = new CU14ReversarTransaccion(
                new Datos(dsl),
                new ReversoRepositorio(),
                new SolicitudReversoRepositorio(),
                new CuentaBilleteraRepositorio(),
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new CargoDelReverso(
                        new ReversoRepositorio(),
                        new OrdenRetiroRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        Reloj.delSistema(),
                        new Outbox("nucleo_financiero")),
                new ContraAsientoDelReverso(
                        new ReversoRepositorio(),
                        new CU24RegistrarAsiento(
                                new CuentaContableRepositorio(),
                                new AsientoRepositorio(),
                                new Outbox("nucleo_financiero"),
                                Reloj.delSistema()),
                        new bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio()),
                bo.aportaya.nucleofinanciero.ReversosDePrueba.cuotaPorQr(),
                new bo.aportaya.nucleofinanciero.aplicacion.FrenoDelReverso(
                        new bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio(), false));
        // Los dos son personal del backoffice, como pide el permiso de la ruta.
        var quienPide = ComoElServicio.operador(contextoDe(usuario()));
        var quienAutoriza = ComoElServicio.operador(contextoDe(usuario()));
        var solicitud = transaccion.execute(t -> reversoCU.solicitar(
                new EntradaReverso(
                        "rev-" + UUID.randomUUID(),
                        pago.transaccionId(),
                        "ERROR_OPERATIVO",
                        "Retiro pagado a una cuenta equivocada del negocio, se devuelve el importe al socio"),
                reversoCU.porComprobar(pago.transaccionId(), quienPide),
                quienPide));
        var reverso = transaccion.execute(t -> reversoCU.autorizar(
                solicitud.solicitudId(), reversoCU.porComprobar(pago.transaccionId(), quienAutoriza), quienAutoriza));

        assertThat(reverso.generaObligacionDeRestitucion()).isFalse();
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo("1000.00");
        assertThat(billetera().saldo().disponible().monto()).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.transaccion_billetera
                        WHERE tipo = 'REVERSO' AND origen_id = ?
                        """,
                        pago.transaccionId()))
                .isEqualTo(1);
        System.out.println("REVERSA | retiro PAGADO 300.00 reversado (CU-14, cuatro ojos): espejo de la transaccion "
                + "del pago" + AsientoDelLibro.de(dslFixtura, reverso.transaccionReversoId())
                + " | saldo del socio 700.00 -> "
                + saldoDelLibro(cuentaDelSocio).toPlainString()
                + " | asiento del mayor enlazado: ninguno (el retiro no lo trae, ver REPORTE)");
    }
}
