package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.ComprobanteQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaPagoQr;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio.Qr;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-12 · pagar el QR de una PERSONA: una transferencia comun entre billeteras, atada al QR en la misma transaccion. El de un
 * negocio se paga por {@link PagarANegocioPorQr}. En los dos casos el {@link AutorizacionDePago.Permiso} es obligatorio.
 */
@Service
public class PagarAPersonaPorQr {

    private static final String P2P = "TRANSFERENCIA_P2P";

    private final Datos datos;
    private final QrInterno internos;
    private final CuentaBilleteraRepositorio cuentas;
    private final QrRepositorio qrs;
    private final LibroDeBilletera libro;
    private final CU12TransferirSaldo transferencias;
    private final AutorizacionDePago autorizacion;
    private final Outbox outbox;
    private final Reloj reloj;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public PagarAPersonaPorQr(
            Datos datos,
            QrInterno internos,
            CuentaBilleteraRepositorio cuentas,
            QrRepositorio qrs,
            LibroDeBilletera libro,
            CU12TransferirSaldo transferencias,
            AutorizacionDePago autorizacion,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.internos = internos;
        this.cuentas = cuentas;
        this.qrs = qrs;
        this.libro = libro;
        this.transferencias = transferencias;
        this.autorizacion = autorizacion;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /**
     * El comprobante si ESTA persona ya hizo este pago entre personas con esta clave: no mueve nada y no pide otra
     * confirmacion. Una clave de otro pago se rechaza.
     */
    @Transactional
    public Optional<ComprobanteQr> previo(EntradaPagoQr entrada, ContextoSesion ctx) {
        UUID id = internos.identificar(entrada.contenido());
        return datos.conContexto(ctx, dsl -> {
            if (libro.porClaveIdempotencia(dsl, ctx.usuarioId(), P2P, entrada.claveIdempotencia())
                    .isEmpty()) {
                return Optional.empty();
            }
            var qr = qrs.ver(dsl, id).orElseThrow(QrInterno::noValido);
            var usado = pagoPrevio(dsl, qr, entrada, ctx);
            if (usado.isEmpty() && qr.esDinamico()) {
                throw claveDeOtroPago();
            }
            // El estatico no guarda quien lo pago: la transferencia, que ya existe, se compara y se devuelve.
            return usado.isPresent()
                    ? usado
                    : Optional.of(transferir(dsl, qr, ReglasDeQr.importeConfirmado(qr, entrada), entrada, ctx));
        });
    }

    public ComprobanteQr pagar(EntradaPagoQr entrada, AutorizacionDePago.Permiso permiso, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID id = internos.identificar(entrada.contenido());
        return transferencias.intento(
                ctx,
                () -> datos.conContexto(ctx, dsl -> {
                    // Los reintentos simultaneos de la misma clave se turnan ANTES de mirar si ya se pago y de gastar
                    // la
                    // evidencia.
                    libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), P2P, entrada.claveIdempotencia());
                    var qr = qrs.bloquear(dsl, id).orElseThrow(QrInterno::noValido);
                    var repetido = pagoPrevio(dsl, qr, entrada, ctx);
                    if (repetido.isPresent()) {
                        return repetido.get();
                    }
                    ReglasDeQr.exigirVigente(qr, ahora);
                    if (qrs.negocioDe(dsl, qr.cuentaId()).isPresent()) {
                        // Un negocio cobra por PagarANegocioPorQr (verificado y con asiento), nunca como transferencia
                        // entre
                        // personas.
                        throw QrInterno.noValido();
                    }
                    Dinero importe = ReglasDeQr.importeConfirmado(qr, entrada);
                    if (qr.cuentaId().equals(entrada.cuentaOrigenId())) {
                        throw new ErrorDeNegocio(CodigoError.de(12, 2), "No podes pagarte un QR a vos mismo.");
                    }
                    boolean esReintento = libro.porClaveIdempotencia(
                                    dsl, ctx.usuarioId(), P2P, entrada.claveIdempotencia())
                            .isPresent();
                    if (esReintento && qr.esDinamico()) {
                        // La clave ya es de otra transaccion (una transferencia, u otro QR): este cobro no se da por
                        // pagado con
                        // ella.
                        throw claveDeOtroPago();
                    }
                    if (!esReintento) {
                        autorizacion.gastar(dsl, permiso, QrInterno.confirmado(qr, importe, entrada), ctx);
                    }
                    var comprobante = transferir(dsl, qr, importe, entrada, ctx);
                    if (qr.esDinamico() && !qrs.usar(dsl, qr.id(), comprobante.transaccionId(), ahora)) {
                        throw new ErrorDeNegocio(CodigoError.de(12, 9), "Ese QR ya se uso.");
                    }
                    if (!esReintento) {
                        outbox.emitir(
                                dsl,
                                new EventoDominio(
                                        "nucleo_financiero.qr_pagado",
                                        "qr_transferencia",
                                        qr.id(),
                                        Map.of(
                                                "transaccionId",
                                                comprobante.transaccionId().toString()),
                                        UUID.fromString(ctx.traza().id())));
                    }
                    return comprobante;
                }));
    }

    private static ErrorDeNegocio claveDeOtroPago() {
        return new ErrorDeNegocio(CodigoError.de(12, 6), "La clave de idempotencia ya identifica otro pago.");
    }

    private ComprobanteQr transferir(DSLContext dsl, Qr qr, Dinero importe, EntradaPagoQr entrada, ContextoSesion ctx) {
        var salida = transferencias.ejecutar(
                new EntradaTransferencia(
                        entrada.claveIdempotencia(),
                        entrada.cuentaOrigenId(),
                        qr.cuentaId(),
                        importe,
                        qr.concepto().orElse("Pago por QR"),
                        Optional.empty(),
                        Optional.empty()),
                ctx);
        return internos.comprobante(dsl, qr, salida.transaccionId(), importe, salida.saldoDespues());
    }

    /** Si este mismo pago ya se hizo (misma persona, misma clave) se devuelve su comprobante, no un error. */
    private Optional<ComprobanteQr> pagoPrevio(DSLContext dsl, Qr qr, EntradaPagoQr entrada, ContextoSesion ctx) {
        if (!qr.esDinamico() || qr.transaccionId().isEmpty()) {
            return Optional.empty();
        }
        var mia = libro.porClaveIdempotencia(dsl, ctx.usuarioId(), P2P, entrada.claveIdempotencia());
        if (mia.isPresent() && mia.get().equals(qr.transaccionId().get())) {
            var saldo = cuentas.ver(dsl, entrada.cuentaOrigenId()).orElseThrow();
            return Optional.of(
                    internos.comprobante(dsl, qr, mia.get(), qr.monto().orElseThrow(), saldo.disponible()));
        }
        return Optional.empty();
    }
}
