package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaAcreditacion;
import bo.aportaya.nucleofinanciero.dominio.MotivoSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.RecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio.Orden;
import bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El banco cobro una recarga: o se suma al saldo, o queda registrada con su asiento y su motivo (R-BIL-42, CU-174). Nunca nada
 * en el medio.
 *
 * <p>Que se puede sumar se decide <b>antes de escribir y sin lanzar</b>: quien consulta al banco puede tener tomada la orden en
 * su transaccion, y un error adentro la desharia entera, con el registro incluido.
 */
@Service
public class RecibirPagoDeRecarga {

    private static final Logger BITACORA = LoggerFactory.getLogger(RecibirPagoDeRecarga.class);

    /** Uno de los dos, o ninguno: ese cobro del banco ya se conto en otra orden, o es el que se devolvio. */
    public record Recibo(Optional<SalidaAcreditacion> acreditada, Optional<MotivoSinAcreditar> motivo) {
        static Recibo sinEfecto() {
            return new Recibo(Optional.empty(), Optional.empty());
        }
    }

    private final Datos datos;
    private final OrdenRecargaRepositorio ordenes;
    private final CuentaBilleteraRepositorio cuentas;
    private final RecargaSinAcreditarRepositorio sinAcreditar;
    private final AbonoDeRecarga abono;
    private final CU10RecargarSaldo recargas;
    private final Reloj reloj;

    public RecibirPagoDeRecarga(
            Datos datos,
            OrdenRecargaRepositorio ordenes,
            CuentaBilleteraRepositorio cuentas,
            RecargaSinAcreditarRepositorio sinAcreditar,
            AbonoDeRecarga abono,
            CU10RecargarSaldo recargas,
            Reloj reloj) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.cuentas = cuentas;
        this.sinAcreditar = sinAcreditar;
        this.abono = abono;
        this.recargas = recargas;
        this.reloj = reloj;
    }

    /** Repetirlo no repite nada: devuelve lo que ya paso con ese cobro. */
    @Transactional
    public Recibo recibir(UUID ordenId, Confirmacion confirmacion, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = ordenes.bloquear(dsl, ordenId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(10, 5), "Esa orden no existe."));
            ReglasDeRecarga.exigirConfirmacionAutentica(ordenId, confirmacion, ahora);
            var cuenta = cuentas.bloquear(dsl, orden.cuentaId()).orElseThrow();
            if (!ctx.esSistema() && !ctx.usuarioId().equals(cuenta.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(10, 4), "Solo el titular puede confirmar esta recarga.");
            }

            String cobro = confirmacion.transaccionProveedor().toString();
            if (cobro.equals(orden.referenciaExterna())) {
                return "ACREDITADA".equals(orden.estado())
                        ? new Recibo(Optional.of(recargas.resultadoConfirmado(ordenId, ctx)), Optional.empty())
                        : Recibo.sinEfecto();
            }
            var registrada = Datos.comoSistema(dsl, () -> sinAcreditar.porTransaccion(dsl, cobro));
            if (registrada.isPresent()) {
                return registrada.get().ordenId().equals(ordenId)
                        ? new Recibo(
                                Optional.empty(), Optional.of(registrada.get().motivo()))
                        : Recibo.sinEfecto();
            }
            if (ordenes.yaAcreditoOtra(dsl, cobro, ordenId)
                    || confirmacion.monto().esCero()
                    || confirmacion.monto().esNegativo()) {
                return Recibo.sinEfecto();
            }

            OffsetDateTime pagadaEn = ReglasDeRecarga.fechaDelPago(orden, confirmacion, ahora);
            var motivo = motivoSinAcreditar(dsl, orden, cuenta, confirmacion, pagadaEn, ctx);
            if (motivo.isEmpty()) {
                return new Recibo(Optional.of(recargas.acreditar(ordenId, confirmacion, ctx)), Optional.empty());
            }
            registrar(dsl, orden, cuenta, confirmacion, motivo.get(), pagadaEn, ahora, ctx);
            return new Recibo(Optional.empty(), motivo);
        });
    }

    private Optional<MotivoSinAcreditar> motivoSinAcreditar(
            DSLContext dsl,
            Orden orden,
            Cuenta cuenta,
            Confirmacion confirmacion,
            OffsetDateTime pagadaEn,
            ContextoSesion ctx) {
        if ("ACREDITADA".equals(orden.estado())) {
            return Optional.of(MotivoSinAcreditar.SEGUNDO_PAGO);
        }
        if (!orden.admitePago()) {
            return Optional.of(MotivoSinAcreditar.ORDEN_CERRADA);
        }
        if (!orden.bruto().equals(confirmacion.monto())) {
            return Optional.of(MotivoSinAcreditar.IMPORTE_DISTINTO);
        }
        return abono.impedimento(dsl, cuenta, orden.acreditado(), pagadaEn, ctx);
    }

    private void registrar(
            DSLContext dsl,
            Orden orden,
            Cuenta cuenta,
            Confirmacion confirmacion,
            MotivoSinAcreditar motivo,
            OffsetDateTime pagadaEn,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        UUID id = UUID.randomUUID();
        Datos.comoSistema(dsl, () -> {
            var asiento = abono.asentarPorAplicar(dsl, orden.id(), id, confirmacion.monto(), ctx);
            sinAcreditar.insertar(
                    dsl,
                    new RecargaSinAcreditar(
                            id,
                            orden.id(),
                            orden.cuentaId(),
                            confirmacion.transaccionProveedor().toString(),
                            confirmacion.monto(),
                            motivo,
                            RecargaSinAcreditarRepositorio.PENDIENTE,
                            asiento,
                            pagadaEn,
                            ahora,
                            Optional.empty()));
            abono.avisarSinAcreditar(
                    dsl,
                    cuenta,
                    orden.id(),
                    id,
                    confirmacion.monto(),
                    UUID.fromString(ctx.traza().id()));
            return null;
        });
        BITACORA.warn("CU-174 · recarga cobrada sin acreditar: id={}, orden={}, motivo={}", id, orden.id(), motivo);
    }
}
