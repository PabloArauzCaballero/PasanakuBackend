package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CargoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ContraAsientoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio.Aviso;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarDevolucion;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;

/** Las personas, los actos y el freno que comparten las pruebas del permiso de una sola devolucion (R-BIL-65). */
abstract class BaseDePermisoDeDevolucion extends BaseDeRetiroDeSocio {

    static final String MOTIVO = "Compra sintetica no entregada, se devuelve al comprador";

    final AtomicReference<Vinculo> vinculo = new AtomicReference<>(Vinculo.AJENA);

    ContextoSesion pide;
    ContextoSesion autoriza;
    ContextoSesion cumple1;
    ContextoSesion cumple2;

    @BeforeEach
    void personas() {
        pide = ComoElServicio.operador(contextoDe(usuario()));
        autoriza = ComoElServicio.operador(contextoDe(usuario()));
        cumple1 = ComoElServicio.operador(contextoDe(usuario()));
        cumple2 = ComoElServicio.operador(contextoDe(usuario()));
    }

    CU14ReversarTransaccion reverso(boolean permisoHabilitado) {
        var reversos = new ReversoRepositorio();
        var asientos = new CU24RegistrarAsiento(
                new CuentaContableRepositorio(),
                new AsientoRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        return new CU14ReversarTransaccion(
                new Datos(dsl),
                reversos,
                new SolicitudReversoRepositorio(),
                new CuentaBilleteraRepositorio(),
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new CargoDelReverso(
                        reversos,
                        new OrdenRetiroRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        Reloj.delSistema(),
                        new Outbox("nucleo_financiero")),
                new ContraAsientoDelReverso(reversos, asientos, new AsientoRepositorio()),
                bo.aportaya.nucleofinanciero.ReversosDePrueba.cuotaPorQr(),
                new FrenoDelReverso(new LiberacionDeDevolucionRepositorio(), permisoHabilitado));
    }

    LiberarDevolucion permisos(boolean habilitado) {
        return new LiberarDevolucion(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new LiberacionDeDevolucionRepositorio(),
                new SolicitudReversoRepositorio(),
                new ReversoRepositorio(),
                (negocio, persona) -> vinculo.get(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                bo.aportaya.nucleofinanciero.aplicacion.RastrosDePrueba.delLibro(),
                habilitado);
    }

    /** Una venta liberada al socio y el reverso de esa venta pedido, a la espera de autorizacion. */
    UUID devolucionPedida() {
        UUID persona = usuario();
        UUID venta = ventaLiberada(persona, billetera(persona, "500.00"), socio, "250.00");
        var cu = reverso(true);
        return transaccion
                .execute(t -> cu.solicitar(
                        new EntradaReverso("rev-" + UUID.randomUUID(), venta, "ERROR_OPERATIVO", MOTIVO),
                        cu.porComprobar(venta, pide),
                        pide))
                .solicitudId();
    }

    void autorizar(boolean habilitado, UUID solicitud) {
        var cu = reverso(habilitado);
        transaccion.execute(t -> {
            var original = cu.verSolicitud(solicitud, autoriza).transaccionOriginalId();
            return cu.autorizar(solicitud, cu.porComprobar(original, autoriza), autoriza);
        });
    }

    void frenar() {
        enPublicidad.set(java.util.Optional.of(new Freno(true, 1)));
        frenos().aplicar(new Aviso(UUID.randomUUID(), UUID.randomUUID(), socio, new Freno(true, 1)));
    }

    int movimientos() {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera")
                .get(0, Integer.class);
    }

    static void rechaza(Runnable accion, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }
}
