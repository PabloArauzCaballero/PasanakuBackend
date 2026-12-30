package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites.EntradaLimites;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.ComprobanteQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaPagoQr;
import bo.aportaya.nucleofinanciero.dominio.DescripcionDeMovimiento;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio.Qr;
import bo.aportaya.nucleofinanciero.infraestructura.SalidaDeDinero;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-12 · pagar con saldo el QR de un negocio, en el local: el negocio lo tiene disponible AL INSTANTE (decision del
 * usuario). No confundir con la compra en la tienda (CU-139), que sigue retenida hasta confirmar la entrega.
 *
 * <p><b>Asiento</b>: debito a la persona por el importe; credito al negocio por importe menos comision y, si la hay, credito
 * a ingresos. Movimiento, asiento del mayor, consumo del QR y evento van en UNA transaccion. La comision la dice {@link
 * ComisionDelQrEnElLocal} (hoy cero) y se sabe antes de abrirla.
 *
 * <p><b>Una sola vez</b>: la operacion se identifica por (persona, clave). Ese identificador es el {@code origen_id} de la
 * transaccion, unico en la base para {@code COMPRA_A_ALIADO}, ademas de la unicidad por clave: ni dos reintentos a la vez ni
 * otro camino lo pagan dos veces. El QR dinamico, ademas, se consume.
 */
@Service
public class PagarANegocioPorQr {

    static final String ORIGEN = CU13PagarAlAliado.ORIGEN;
    /** El catalogo no tiene un limite de compra: consume el de transferencia (ambiguedad A3, no se inventa uno). */
    private static final String CONCEPTO_DE_LIMITE = "TRANSFERENCIA";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final QrInterno internos;
    private final QrRepositorio qrs;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentasDeSistemaRepositorio sistema;
    private final LibroDeBilletera libro;
    private final CU40EvaluarLimites limites;
    private final AsientoEspejoDeSalida asientos;
    private final ComisionDelQrEnElLocal comisiones;
    private final AutorizacionDePago autorizacion;
    private final Outbox outbox;
    private final Reloj reloj;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public PagarANegocioPorQr(
            Datos datos,
            PlatformTransactionManager transacciones,
            QrInterno internos,
            QrRepositorio qrs,
            CuentaBilleteraRepositorio cuentas,
            CuentasDeSistemaRepositorio sistema,
            LibroDeBilletera libro,
            CU40EvaluarLimites limites,
            AsientoEspejoDeSalida asientos,
            ComisionDelQrEnElLocal comisiones,
            AutorizacionDePago autorizacion,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.internos = internos;
        this.qrs = qrs;
        this.cuentas = cuentas;
        this.sistema = sistema;
        this.libro = libro;
        this.limites = limites;
        this.asientos = asientos;
        this.comisiones = comisiones;
        this.autorizacion = autorizacion;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** El comprobante si ESTA persona ya hizo este pago con esta clave; una clave de otro pago se rechaza. */
    public Optional<ComprobanteQr> previo(EntradaPagoQr entrada, ContextoSesion ctx) {
        UUID qrId = internos.identificar(entrada.contenido());
        return transaccion.execute(t -> datos.conContexto(
                ctx, dsl -> previo(dsl, qrs.ver(dsl, qrId).orElseThrow(QrInterno::noValido), entrada, ctx)));
    }

    /** Quien llama ya comprobo que el negocio puede cobrar ({@link CobroPorQr}). */
    public ComprobanteQr pagar(EntradaPagoQr entrada, AutorizacionDePago.Permiso permiso, ContextoSesion ctx) {
        UUID qrId = internos.identificar(entrada.contenido());
        Dinero importe = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            var qr = qrs.ver(dsl, qrId).orElseThrow(QrInterno::noValido);
            ReglasDeQr.exigirVigente(qr, ahora());
            return ReglasDeQr.importeConfirmado(qr, entrada);
        }));
        UUID pagoId = pagoDe(ctx, entrada);
        Optional<Dinero> comision = comisiones.de(pagoId, importe);
        if (comision.isEmpty()) {
            return hechoPorOtroEnvio(qrId, entrada, ctx);
        }
        return transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> escribir(dsl, qrId, pagoId, comision.get(), entrada, permiso, ctx)));
    }

    /**
     * Sin comision no se paga, pero otro envio del MISMO pago pudo haberlo hecho: si ya esta, se devuelve su comprobante.
     * Y si no esta, tampoco se afirma que no se cobro: el otro puede estar por escribir.
     */
    private ComprobanteQr hechoPorOtroEnvio(UUID qrId, EntradaPagoQr entrada, ContextoSesion ctx) {
        return transaccion
                .execute(t -> datos.conContexto(ctx, dsl -> {
                    libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), ORIGEN, entrada.claveIdempotencia());
                    return previo(dsl, qrs.ver(dsl, qrId).orElseThrow(QrInterno::noValido), entrada, ctx);
                }))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 14),
                        "Todavia no pudimos confirmar tu pago. Volve a intentar: si ya se hizo, vas a ver el mismo"
                                + " comprobante y no se cobra de nuevo."));
    }

    private ComprobanteQr escribir(
            DSLContext dsl,
            UUID qrId,
            UUID pagoId,
            Dinero comision,
            EntradaPagoQr entrada,
            AutorizacionDePago.Permiso permiso,
            ContextoSesion ctx) {
        libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), ORIGEN, entrada.claveIdempotencia());
        var qr = qrs.bloquear(dsl, qrId).orElseThrow(QrInterno::noValido);
        var repetido = previo(dsl, qr, entrada, ctx);
        if (repetido.isPresent()) {
            return repetido.get();
        }
        OffsetDateTime ahora = ahora();
        ReglasDeQr.exigirVigente(qr, ahora);
        Dinero importe = ReglasDeQr.importeConfirmado(qr, entrada);
        autorizacion.gastar(dsl, permiso, QrInterno.confirmado(qr, importe, entrada), ctx);
        Dinero alNegocio = CU13PagarAlAliado.repartir(importe, comision);
        Dinero comisionCobrada = importe.menos(alNegocio);

        UUID persona = entrada.cuentaOrigenId();
        var patas = new ArrayList<Pata>();
        patas.add(Pata.debito(persona, importe, DescripcionDeMovimiento.PAGO_EN_UN_NEGOCIO));
        patas.add(Pata.credito(qr.cuentaId(), alNegocio, DescripcionDeMovimiento.COBRO_EN_EL_LOCAL));
        var involucradas = new ArrayList<>(List.of(persona, qr.cuentaId()));
        if (!comisionCobrada.esCero()) {
            UUID ingresos = sistema.ingresosDePlataforma(dsl, importe.moneda())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(13, 7), "No hay la cuenta de ingresos activa en " + importe.moneda()));
            patas.add(Pata.credito(ingresos, comisionCobrada, "Comision por cobro en el local"));
            involucradas.add(ingresos);
        }
        ReglasDeEjecucion.bloquearEnOrden(dsl, cuentas, involucradas);
        exigirQuePuedaPagar(dsl, persona, importe, ctx);
        exigirQuePuedaCobrar(dsl, qr);
        var aplicados = limites.exigirDentroDe(dsl, new EntradaLimites(persona, CONCEPTO_DE_LIMITE, importe), ctx);

        UUID transaccionId = UUID.randomUUID();
        UUID asiento = asientos.asentar(
                dsl, transaccionId, persona, patas, "Pago en un negocio por QR, cobro " + qr.id(), ctx);
        libro.registrarVinculada(
                dsl,
                transaccionId,
                ORIGEN,
                ORIGEN,
                pagoId,
                "APP",
                importe,
                entrada.claveIdempotencia(),
                Optional.of(ctx.usuarioId()),
                patas,
                new Vinculos(Optional.empty(), Optional.of(asiento)),
                ahora);
        limites.acumularDentroDe(dsl, persona, aplicados, importe);
        if (qr.esDinamico() && !qrs.usar(dsl, qr.id(), transaccionId, ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(12, 9), "Ese QR ya se uso.");
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.qr_pagado",
                        "qr_transferencia",
                        qr.id(),
                        Map.of(
                                "transaccionId", transaccionId.toString(),
                                "monto", importe.monto().toPlainString(),
                                "moneda", importe.moneda().name(),
                                "socioComercialId",
                                        qrs.negocioDe(dsl, qr.cuentaId())
                                                .map(UUID::toString)
                                                .orElse("")),
                        UUID.fromString(ctx.traza().id())));
        return comprobante(dsl, qr, transaccionId, importe, entrada);
    }

    private void exigirQuePuedaPagar(DSLContext dsl, UUID persona, Dinero importe, ContextoSesion ctx) {
        var origen = cuentas.ver(dsl, persona)
                // BOLA: pagar con una billetera ajena no se autoriza con el permiso de la ruta.
                .filter(c -> ctx.usuarioId().equals(c.usuarioId()))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(12, 2), "La billetera de origen no es tuya."));
        if (!SalidaDeDinero.puedeSacar(origen)) {
            throw new ErrorDeNegocio(CodigoError.de(12, 3), SalidaDeDinero.NO_DISPONIBLE);
        }
        if (importe.moneda() != origen.moneda()) {
            throw new ErrorDeNegocio(CodigoError.de(12, 2), "Tu billetera no es en la moneda del cobro.");
        }
        if (importe.esMayorQue(origen.disponible())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 1), "Tu disponible no alcanza: tenes " + origen.disponible() + ".");
        }
    }

    private void exigirQuePuedaCobrar(DSLContext dsl, Qr qr) {
        boolean operativa = Datos.comoSistema(
                dsl, () -> cuentas.ver(dsl, qr.cuentaId()).orElseThrow().operativa());
        if (!operativa) {
            throw new ErrorDeNegocio(CodigoError.de(12, 13), "Este negocio no puede cobrar en este momento.");
        }
    }

    /**
     * Repetir la clave es repetir el MISMO pago: misma billetera, mismo negocio, mismo importe. Si algo cambia, la clave ya
     * identifica otro y devolver aquel comprobante diria que se pago lo que no se pago.
     */
    private Optional<ComprobanteQr> previo(DSLContext dsl, Qr qr, EntradaPagoQr entrada, ContextoSesion ctx) {
        return libro.porClaveIdempotencia(dsl, ctx.usuarioId(), ORIGEN, entrada.claveIdempotencia())
                .map(id -> {
                    Dinero pagado = libro.resumen(dsl, id).orElseThrow().monto();
                    boolean mismoImporte = entrada.monto().map(pagado::equals).orElse(false);
                    boolean mismoQr = !qr.esDinamico()
                            || qr.transaccionId().filter(id::equals).isPresent();
                    if (!mismoImporte
                            || !mismoQr
                            || !libro.tocaLaCuenta(dsl, id, entrada.cuentaOrigenId(), "DEBITO")
                            || !libro.tocaLaCuenta(dsl, id, qr.cuentaId(), "CREDITO")) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(12, 6), "La clave de idempotencia ya identifica otro pago.");
                    }
                    return comprobante(dsl, qr, id, pagado, entrada);
                });
    }

    private ComprobanteQr comprobante(
            DSLContext dsl, Qr qr, UUID transaccionId, Dinero importe, EntradaPagoQr entrada) {
        var saldo = cuentas.ver(dsl, entrada.cuentaOrigenId()).orElseThrow().disponible();
        return new ComprobanteQr(
                transaccionId,
                qr.id(),
                importe,
                internos.destinatario(dsl, qr),
                qr.concepto(),
                saldo,
                qrs.pagadoEn(dsl, transaccionId));
    }

    /** Estable para (persona, clave): el reintento cotiza y escribe con el mismo identificador. */
    private static UUID pagoDe(ContextoSesion ctx, EntradaPagoQr entrada) {
        return UUID.nameUUIDFromBytes(("pago-qr-negocio|" + ctx.usuarioId() + "|" + entrada.claveIdempotencia())
                .getBytes(StandardCharsets.UTF_8));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
