package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.QrEmitido;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-12 / CU-148 · el QR con que un negocio cobra en el local. Es el mismo QR interno de una persona, sobre la cuenta {@code
 * SOCIO_COMERCIAL} (que se abre si el negocio todavia no vendio nada).
 *
 * <p>Quien lo emite lo decide {@code publicidad} en cada pedido y fuera de la transaccion: ADMIN o VENTAS de ese socio, y el
 * socio ACTIVO.
 */
@Service
public class EmitirQrDeNegocio {

    private static final Set<RolDelSocio> COBRAN = Set.of(RolDelSocio.ADMIN, RolDelSocio.VENTAS);
    private static final Moneda MONEDA = Moneda.BOB;

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final AccesoDeSocio acceso;
    private final QrInterno qrs;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentasDeSistemaRepositorio sistema;
    private final Reloj reloj;

    public EmitirQrDeNegocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            AccesoDeSocio acceso,
            QrInterno qrs,
            CuentaBilleteraRepositorio cuentas,
            CuentasDeSistemaRepositorio sistema,
            Reloj reloj) {
        this.datos = datos;
        this.escritura = new TransactionTemplate(transacciones);
        this.acceso = acceso;
        this.qrs = qrs;
        this.cuentas = cuentas;
        this.sistema = sistema;
        this.reloj = reloj;
    }

    public QrEmitido emitir(
            UUID socioId, String modalidad, Optional<Dinero> monto, Optional<String> concepto, ContextoSesion ctx) {
        var representa = acceso.exigirRepresentacion(socioId, ctx, COBRAN, CodigoError.de(148, 1));
        if (!"ACTIVO".equals(representa.estadoSocio())) {
            throw new ErrorDeNegocio(CodigoError.de(12, 13), "Tu negocio no esta activo: todavia no puede cobrar.");
        }
        return emitirAutorizado(socioId, modalidad, monto, concepto, ctx);
    }

    /** Para quien ya comprobo por su lado que ese negocio puede cobrar (el QR de prueba). */
    QrEmitido emitirAutorizado(
            UUID socioId, String modalidad, Optional<Dinero> monto, Optional<String> concepto, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return escritura.execute(t -> datos.conContexto(ctx, dsl -> {
            UUID obligacion = sistema.obligacionConAliados(dsl, MONEDA)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(13, 7), "No hay la cuenta de obligacion con aliados activa en " + MONEDA));
            UUID cuenta = cuentas.deSocioAbriendoSiFalta(
                    dsl,
                    socioId,
                    MONEDA,
                    cuentas.politicaVigente(dsl, MONEDA),
                    cuentas.cuentaContableDe(dsl, obligacion),
                    ahora);
            return qrs.emitirEn(dsl, cuenta, MONEDA, new EntradaQr(cuenta, modalidad, monto, concepto), ahora, ctx);
        }));
    }
}
