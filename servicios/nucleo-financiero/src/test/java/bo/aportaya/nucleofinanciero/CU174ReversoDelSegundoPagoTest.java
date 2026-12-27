package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AcreditarLoCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.Accion;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.BitacoraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ResolucionDeRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-14 sobre una orden con dos pagos sumados: el estado de la orden y su comision son del pago que la acredito, no del otro. */
class CU174ReversoDelSegundoPagoTest extends BaseDeRecargaSinAcreditar {

    private UUID orden;
    private UUID primero;
    private UUID segundo;

    @BeforeEach
    void dosPagos() {
        orden = transaccion
                .execute(t -> recargaCU.solicitar(
                        new SolicitudDeRecarga(
                                "dos-" + UUID.randomUUID(),
                                cuenta,
                                Dinero.de("80.00", Moneda.BOB),
                                Dinero.de("2.00", Moneda.BOB),
                                "QR",
                                Optional.empty(),
                                Optional.of(UUID.randomUUID())),
                        titular))
                .ordenRecargaId();
        cobrada(orden, "80.00", ahora());
        flujo.confirmar(orden, titular);
        primero =
                (UUID) dsl.fetchValue("SELECT transaccion_id FROM nucleo_financiero.orden_recarga WHERE id = ?", orden);
        cobrada(orden, "80.00", ahora());
        catchThrowable(() -> flujo.confirmar(orden, sistema));
        UUID recarga = (UUID) dsl.fetchValue(
                "SELECT id FROM nucleo_financiero.recarga_sin_acreditar WHERE orden_recarga_id = ?", orden);
        var cu174 = new CU174ResolverRecargaSinAcreditar(
                new Datos(dsl),
                new RecargaSinAcreditarRepositorio(),
                new ResolucionDeRecargaRepositorio(),
                new AcreditarLoCobrado(
                        new Datos(dsl),
                        new OrdenRecargaRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        SaldoMaximoDePrueba.abono(),
                        recargaCU),
                new BitacoraRepositorio(),
                Reloj.delSistema());
        UUID propuesta = transaccion
                .execute(t -> cu174.proponer(
                        recarga,
                        Accion.ACREDITAR,
                        "Lo confirme con el extracto de hoy",
                        UUID.randomUUID(),
                        tesoreria()))
                .id();
        transaccion.executeWithoutResult(t -> cu174.aprobar(propuesta, tesoreria()));
        segundo = (UUID) dsl.fetchValue(
                "SELECT transaccion_id FROM nucleo_financiero.recarga_sin_acreditar WHERE id = ?", recarga);
        assertThat(saldo()).isEqualTo(156);
    }

    @Test
    @DisplayName(
            "cuadre: reversar el segundo pago no toca la orden ni avisa la comision; reversar despues el primero si, una vez")
    void primeroElSegundo() {
        reversar(segundo);
        assertThat(saldo()).isEqualTo(78);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(avisosDeCargo()).isZero();

        reversar(primero);
        assertThat(saldo()).isZero();
        assertThat(estado(orden)).isEqualTo("REVERSADA");
        assertThat(avisosDeCargo()).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: en el orden contrario, lo mismo")
    void primeroElPrimero() {
        reversar(primero);
        assertThat(estado(orden)).isEqualTo("REVERSADA");
        assertThat(avisosDeCargo()).isEqualTo(1);

        reversar(segundo);
        assertThat(saldo()).isZero();
        assertThat(estado(orden)).isEqualTo("REVERSADA");
        assertThat(avisosDeCargo()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: los dos reversos a la vez dejan la orden reversada y un solo aviso de comision")
    void aLaVez() {
        CompletableFuture.allOf(
                        CompletableFuture.runAsync(() -> reversar(primero)),
                        CompletableFuture.runAsync(() -> reversar(segundo)))
                .join();
        assertThat(saldo()).isZero();
        assertThat(estado(orden)).isEqualTo("REVERSADA");
        assertThat(avisosDeCargo()).isEqualTo(1);
    }

    private ContextoSesion tesoreria() {
        return ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    private void reversar(UUID movimiento) {
        Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso("rev-" + movimiento, movimiento, "CONTRACARGO", "El banco desconocio ese cobro"),
                // El dueño de la billetera no pide su propio reverso (R-BIL-46).
                Reversos.otraPersona(titular, fixtura.usuario()),
                fixtura.usuario());
    }

    private int avisosDeCargo() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id = ? AND tipo = 'nucleo_financiero.cargo_a_revertir'",
                orden);
    }
}
