package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.MotivoSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.RecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio.Orden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que se ejecuta cuando dos personas resolvieron una recarga sin acreditar (CU-174): se deshace el asiento provisorio y, si
 * corresponde, el importe entra al saldo. Lo escribe el sistema, dentro de la transaccion de la aprobacion.
 *
 * <p>Dos personas no saltan un tope: si la billetera sigue sin admitirlo, se rechaza y la recarga sigue pendiente.
 */
@Service
public class AcreditarLoCobrado {

    private final Datos datos;
    private final OrdenRecargaRepositorio ordenes;
    private final CuentaBilleteraRepositorio cuentas;
    private final AbonoDeRecarga abono;
    private final CU10RecargarSaldo recargas;

    public AcreditarLoCobrado(
            Datos datos,
            OrdenRecargaRepositorio ordenes,
            CuentaBilleteraRepositorio cuentas,
            AbonoDeRecarga abono,
            CU10RecargarSaldo recargas) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.cuentas = cuentas;
        this.abono = abono;
        this.recargas = recargas;
    }

    /** @return la transaccion que la sumo al saldo */
    @Transactional
    public UUID acreditar(RecargaSinAcreditar r, ContextoSesion ctx) {
        ContextoSesion sistema = ReglasDeEjecucion.comoOperacion(ctx);
        return datos.conContexto(sistema, dsl -> {
            var orden = ordenes.bloquear(dsl, r.ordenId()).orElseThrow();
            var cuenta = cuentas.bloquear(dsl, r.cuentaId()).orElseThrow();
            Dinero neto = netoDe(orden, r.monto());
            abono.impedimento(dsl, cuenta, neto, r.pagadaEn(), sistema).ifPresent(motivo -> {
                throw noSePuede(motivo);
            });
            deshacer(dsl, r, "se acredito al saldo", sistema);
            if (r.motivo().esElPagoDeSuOrden() && orden.admitePago()) {
                return recargas.acreditar(
                                orden.id(),
                                new Confirmacion(
                                        orden.id(),
                                        UUID.fromString(r.transaccionProveedor()),
                                        r.monto(),
                                        "CONFIRMADO",
                                        r.pagadaEn()),
                                sistema)
                        .transaccionId();
            }
            // No es el pago que la orden esperaba: entra lo que se cobro y la orden queda como estaba.
            return abono.abonar(
                            dsl,
                            new AbonoDeRecarga.Abono(
                                    cuenta.id(),
                                    cuenta.usuarioId(),
                                    orden.id(),
                                    neto,
                                    "recarga-sin-acreditar:" + r.id(),
                                    r.pagadaEn()),
                            sistema)
                    .transaccionId();
        });
    }

    /** El extracto del banco muestra que esa plata no entro. No hay transaccion: nada toca el saldo. */
    @Transactional
    public UUID anular(RecargaSinAcreditar r, ContextoSesion ctx) {
        ContextoSesion sistema = ReglasDeEjecucion.comoOperacion(ctx);
        return datos.conContexto(sistema, dsl -> {
            deshacer(dsl, r, "el banco no la cobro", sistema);
            return null;
        });
    }

    private void deshacer(DSLContext dsl, RecargaSinAcreditar r, String motivo, ContextoSesion ctx) {
        r.asientoId()
                .ifPresent(asiento -> abono.deshacerPorAplicar(dsl, asiento, "recarga " + r.id() + ": " + motivo, ctx));
    }

    /** Lo cobrado menos lo que el proveedor se queda por esa orden: igual que en cualquier recarga. */
    private static Dinero netoDe(Orden orden, Dinero cobrado) {
        if (cobrado.moneda() != orden.bruto().moneda()) {
            throw noSePuede(MotivoSinAcreditar.IMPORTE_DISTINTO);
        }
        Dinero neto = cobrado.menos(orden.bruto().menos(orden.acreditado()));
        if (neto.esCero() || neto.esNegativo()) {
            throw noSePuede(MotivoSinAcreditar.IMPORTE_DISTINTO);
        }
        return neto;
    }

    private static ErrorDeNegocio noSePuede(MotivoSinAcreditar motivo) {
        return new ErrorDeNegocio(
                CodigoError.de(174, 4),
                "Esa recarga no se puede acreditar: " + motivo.texto() + ".",
                Map.of("motivo", motivo.name()));
    }
}
