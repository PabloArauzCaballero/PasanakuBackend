package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.DestinoDelReembolso;
import bo.aportaya.nucleofinanciero.aplicacion.DevolucionDeCuotaPorQr;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;

/** La pieza del reverso que comparten las bases de prueba que lo arman a mano. */
public final class ReversosDePrueba {

    private ReversosDePrueba() {}

    public static DestinoDelReembolso destinoDelReembolso() {
        return new DestinoDelReembolso(
                new AporteAplicadoRepositorio(),
                (cuenta, moneda) -> Optional.ofNullable(BaseDeAportes.MAPEO.get(cuenta + "." + moneda.name())));
    }

    public static DevolucionDeCuotaPorQr cuotaPorQr() {
        return new DevolucionDeCuotaPorQr(
                new CuentaBilleteraRepositorio(),
                new AporteAplicadoRepositorio(),
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                (cuenta, moneda) -> Optional.ofNullable(BaseDeAportes.MAPEO.get(cuenta + "." + moneda.name())),
                new CU24RegistrarAsiento(
                        new CuentaContableRepositorio(),
                        new AsientoRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema()),
                new LibroDeBilletera());
    }
}
