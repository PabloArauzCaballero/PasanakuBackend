package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.dominio.CobroRecibido.Estado;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-174 · lo que ve la titular de una orden cuyo cobro quedo en revision, contra PostgreSQL real. */
class CU174CobroRecibidoEnLaOrdenTest extends BaseDeRecargaSinAcreditar {

    private ConsultarRecarga consultaDeOrden() {
        return new ConsultarRecarga(
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                new CuentaBilleteraRepositorio(),
                new RecargaSinAcreditarRepositorio());
    }

    private ConsultarRecarga.Vista ver(UUID orden, ContextoSesion quien) {
        return transaccion.execute(t -> consultaDeOrden().ver(orden, quien));
    }

    private UUID conQr(String monto) {
        UUID orden = pedir(monto);
        transaccion.executeWithoutResult(
                t -> new OrdenRecargaRepositorio().guardarQr(dsl, orden, new CobroQr("QR-SINTETICO-1", "PRUEBA")));
        return orden;
    }

    private void cobrarOtroImporte(UUID orden) {
        cobrada(orden, "150.00", ahora());
        assertThat(catchThrowable(() -> flujo.confirmar(orden, sistema))).isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName(
            "Dada una orden pendiente que el banco cobro por otro importe · Cuando su titular la consulta · Entonces ve el cobro en revisión, sin QR, y la orden no cambió")
    void enRevisionSinQr() {
        UUID orden = conQr("200.00");
        assertThat(ver(orden, titular).cobro()).isEmpty();
        assertThat(ver(orden, titular).qr()).isPresent();

        cobrarOtroImporte(orden);
        var vista = ver(orden, titular);

        assertThat(vista.cobro()).hasValueSatisfying(c -> {
            assertThat(c.estado()).isEqualTo(Estado.EN_REVISION);
            assertThat(c.monto().monto()).isEqualByComparingTo("150.00");
        });
        assertThat(vista.qr()).isEmpty();
        assertThat(vista.estado()).isEqualTo("PENDIENTE");
        assertThat(saldo()).isZero();
    }

    @Test
    @DisplayName("Dada una recarga en revisión · Cuando otra persona pide esa orden · Entonces recibe que no existe")
    void soloElTitular() {
        UUID orden = conQr("200.00");
        cobrarOtroImporte(orden);
        var ajena = ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

        assertThat(catchThrowable(() -> ver(orden, ajena)))
                .isInstanceOf(ConsultarRecarga.RecargaNoEncontrada.class);
    }

    @Test
    @DisplayName("Dado un cobro que entra mientras se consulta · Entonces cada respuesta es coherente: o sin cobro o en revisión sin QR")
    void concurrencia() throws Exception {
        UUID orden = conQr("200.00");
        cobrada(orden, "150.00", ahora());
        var hilos = Executors.newFixedThreadPool(5);
        var salida = new CountDownLatch(1);
        try {
            var pago = hilos.submit(() -> {
                salida.await();
                return catchThrowable(() -> flujo.confirmar(orden, sistema));
            });
            var consultas = new ArrayList<java.util.concurrent.Future<ConsultarRecarga.Vista>>();
            for (int i = 0; i < 40; i++) {
                consultas.add(hilos.submit(() -> {
                    salida.await();
                    return ver(orden, titular);
                }));
            }
            salida.countDown();
            assertThat(pago.get(60, TimeUnit.SECONDS)).isInstanceOf(ErrorDeNegocio.class);
            for (var consulta : consultas) {
                var vista = consulta.get(60, TimeUnit.SECONDS);
                assertThat(vista.estado()).isEqualTo("PENDIENTE");
                // El QR se pide despues de leer el cobro: nunca conviven.
                assertThat(vista.cobro().isPresent() && vista.qr().isPresent()).isFalse();
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(ver(orden, titular).cobro())
                .hasValueSatisfying(c -> assertThat(c.estado()).isEqualTo(Estado.EN_REVISION));
    }
}
