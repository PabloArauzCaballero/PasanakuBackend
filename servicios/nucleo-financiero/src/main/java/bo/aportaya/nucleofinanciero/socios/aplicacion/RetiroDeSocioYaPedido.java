package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;

/**
 * Condicion 181 · el retiro que el negocio ya pidio con esa clave. Se busca antes que nada: si en el medio cambio la cuenta de
 * destino, el rol de quien pide o la bandera, contestar «no se puede» seria decir que la plata no salio, y salio. Va adentro de la
 * transaccion de quien llama.
 */
final class RetiroDeSocioYaPedido {

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaDelNegocioRepositorio destinos;
    private final BilleteraDeSocioRepositorio libro;
    private final OrdenRetiroRepositorio ordenes;

    RetiroDeSocioYaPedido(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            CuentaDelNegocioRepositorio destinos,
            BilleteraDeSocioRepositorio libro,
            OrdenRetiroRepositorio ordenes) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.destinos = destinos;
        this.libro = libro;
        this.ordenes = ordenes;
    }

    /** Espera a la que se este pidiendo con esa clave. Quien llama exige el permiso de verlo antes de mostrarlo. */
    Optional<Hecho> buscar(UUID socioId, Dinero monto, String clave, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    cuentas.deSocio(dsl, socioId, monto.moneda())
                            .ifPresent(cuenta -> ordenes.bloquearIdempotencia(dsl, cuenta, clave));
                    return libro.retiroConClave(dsl, socioId, clave)
                            .flatMap(id -> ordenes.ver(dsl, id))
                            .map(orden -> new Hecho(
                                    orden.cuentaId(),
                                    orden.solicitado(),
                                    new CU11RetirarSaldo.SalidaRetiro(
                                            orden.id(),
                                            orden.estado(),
                                            orden.costo(),
                                            orden.neto(),
                                            orden.retencionId().orElse(null)),
                                    destinos.porId(dsl, orden.instrumentoDestinoId())
                                            .orElseThrow()
                                            .enmascarado()));
                }));
    }

    /** @param destino la cuenta a la que se pidio, aunque hoy el negocio tenga otra. */
    record Hecho(UUID cuenta, Dinero monto, CU11RetirarSaldo.SalidaRetiro salida, String destino) {

        void exigirMismoImporte(Dinero pedido) {
            if (!monto.equals(pedido)) {
                throw new ErrorDeNegocio(CodigoError.de(11, 13), "La clave de idempotencia ya identifica otro retiro.");
            }
        }
    }
}
