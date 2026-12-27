package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.RegistrarDiscrepancia.EntradaDiscrepancia;
import bo.aportaya.nucleofinanciero.dominio.DiscrepanciaDelProveedor;
import bo.aportaya.nucleofinanciero.dominio.DiscrepanciaDelProveedor.Tipo;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio.Orden;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Coordina red y transacciones sin mantener locks mientras espera al proveedor.
 *
 * <p>Cuatro desenlaces al confirmar, y solo el primero mueve saldo: el proveedor cobro
 * la orden por el importe esperado, aunque haya vencido (se acredita una vez); la cobro y no
 * se puede sumar al saldo (queda para Tesoreria, CU-174); el proveedor <b>contradice</b> lo que
 * el libro ya sabe o lo que la orden espera (se registra una discrepancia y el saldo no
 * cambia); el proveedor todavia no sabe o no contesta (la orden sigue como estaba).
 */
@Service
public class RecargasConProveedor {
    private static final String REFERENCIA = "ORDEN_RECARGA";

    private final CU10RecargarSaldo recargas;
    private final RecibirPagoDeRecarga pagos;
    private final CU10RechazarRecarga rechazos;
    private final ProveedorDeRecargas proveedor;
    private final CotizarOperacion cotizaciones;
    private final OrdenesExistentes existentes;
    private final RegistrarDiscrepancia discrepancias;
    private final QrDeLaRecarga qrs;

    public RecargasConProveedor(
            CU10RecargarSaldo recargas,
            RecibirPagoDeRecarga pagos,
            CU10RechazarRecarga rechazos,
            ProveedorDeRecargas proveedor,
            CotizarOperacion cotizaciones,
            OrdenesExistentes existentes,
            RegistrarDiscrepancia discrepancias,
            QrDeLaRecarga qrs) {
        this.recargas = recargas;
        this.pagos = pagos;
        this.rechazos = rechazos;
        this.proveedor = proveedor;
        this.cotizaciones = cotizaciones;
        this.existentes = existentes;
        this.discrepancias = discrepancias;
        this.qrs = qrs;
    }

    public CU10RecargarSaldo.SalidaSolicitud solicitar(SolicitudDeRecarga entrada, ContextoSesion ctx) {
        return solicitarConQr(entrada, ctx).salida();
    }

    /**
     * Abre la orden y devuelve, ademas, el QR dinamico que el proveedor emitio para pagarla. El QR se
     * guarda en una transaccion propia DESPUES de hablar con el proveedor: la red nunca va dentro de la
     * transaccion. Si el proveedor no emite QR, la orden sigue valida y el QR viaja vacio.
     */
    public Solicitada solicitarConQr(SolicitudDeRecarga entrada, ContextoSesion ctx) {
        // El precio lo dicta tarifas y se confirma contra la cotizacion que la persona vio. Un reintento
        // de una orden ya abierta no exige una cotizacion vigente: ya se acepto la primera vez.
        var costo = cotizaciones.confirmar(
                CotizarOperacion.Operacion.RECARGA,
                entrada.cuentaBilleteraId(),
                entrada.monto(),
                entrada.claveIdempotencia(),
                entrada.cotizacionId(),
                existentes.recarga(entrada.cuentaBilleteraId(), entrada.claveIdempotencia(), ctx));
        var salida = recargas.solicitar(
                new SolicitudDeRecarga(
                        entrada.claveIdempotencia(),
                        entrada.cuentaBilleteraId(),
                        entrada.monto(),
                        costo.costo(),
                        entrada.medio(),
                        entrada.instrumentoFondeoId(),
                        costo.cotizacionId()),
                ctx);
        // La intencion ya esta persistida. Un timeout mantiene la misma referencia
        // para consultar/reintentar, nunca autoriza un abono.
        Optional<CobroQr> qr = proveedor
                .solicitar(salida.ordenRecargaId(), entrada.monto())
                .flatMap(cobro -> qrs.guardar(salida.ordenRecargaId(), cobro, ctx));
        return new Solicitada(salida, qr);
    }

    public record Solicitada(CU10RecargarSaldo.SalidaSolicitud salida, Optional<CobroQr> qr) {}

    /**
     * Tesoreria fuerza una consulta al banco sin esperar a la consulta automatica (H3.S2.M3). No es un segundo
     * camino para acreditar: el banco es quien dice si la orden se pago, y sin su confirmacion por el importe exacto
     * no se mueve nada. Quien fuerza no tiene que ser la titular (el permiso {@code RECARGA_ACREDITAR} se exige en el
     * controlador); la acreditacion la escribe el Sistema, conservando en el contexto a quien la pidio.
     */
    public CU10RecargarSaldo.SalidaAcreditacion forzarConsulta(UUID ordenId, ContextoSesion ctx) {
        return confirmar(ordenId, ReglasDeEjecucion.comoOperacion(ctx));
    }

    public CU10RecargarSaldo.SalidaAcreditacion confirmar(UUID ordenId, ContextoSesion ctx) {
        var orden = recargas.consultarPropia(ordenId, ctx);
        Confirmacion confirmacion;
        try {
            confirmacion = proveedor.consultar(ordenId);
        } catch (DiscrepanciaDelProveedor d) {
            return discrepancia(orden, d.tipo(), d.huella(), Optional.empty(), d.getMessage(), ctx);
        }
        if (!orden.id().equals(confirmacion.referencia())) {
            return discrepancia(
                    orden,
                    Tipo.REFERENCIA_DISTINTA,
                    huellaDe(confirmacion),
                    Optional.empty(),
                    "El proveedor respondio por otra referencia.",
                    ctx);
        }
        if ("CONFIRMADO".equals(confirmacion.estado())) {
            return cobrada(orden, confirmacion, ctx);
        }
        if (!orden.bruto().equals(confirmacion.monto())) {
            return montoDistinto(orden, confirmacion, ctx);
        }
        if ("ACREDITADA".equals(orden.estado())) {
            return contradiccion(
                    orden, confirmacion, "El libro ya acredito esta orden y el proveedor no la da por paga.", ctx);
        }
        if (!"PENDIENTE".equals(orden.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "Esa orden ya esta " + orden.estado() + ".");
        }
        if ("RECHAZADO".equals(confirmacion.estado())) {
            rechazos.rechazar(orden.id(), ctx);
            throw new ErrorDeNegocio(CodigoError.de(10, 5), "El proveedor rechazo la recarga.");
        }
        throw new ErrorDeNegocio(
                CodigoError.de(10, 5), "La recarga sigue pendiente: el proveedor todavia no la confirma.");
    }

    /**
     * El proveedor la cobro: llega al saldo o queda para Tesoreria. Si ademas contradice lo que el libro sabe, se guarda la
     * evidencia. Vencida no es una contradiccion: la persona pago (CU-174).
     */
    private CU10RecargarSaldo.SalidaAcreditacion cobrada(Orden orden, Confirmacion confirmacion, ContextoSesion ctx) {
        var recibo = pagos.recibir(orden.id(), confirmacion, ctx);
        if (recibo.acreditada().isPresent()) {
            return recibo.acreditada().get();
        }
        if (recibo.motivo().isEmpty()) {
            return contradiccion(orden, confirmacion, "Ese cobro del proveedor ya se conto en el libro.", ctx);
        }
        return switch (recibo.motivo().get()) {
            case IMPORTE_DISTINTO -> montoDistinto(orden, confirmacion, ctx);
            case SEGUNDO_PAGO ->
                contradiccion(orden, confirmacion, "El libro ya acredito esta orden con otro cobro.", ctx);
            case ORDEN_CERRADA ->
                contradiccion(orden, confirmacion, "El proveedor cobro una orden que el libro ya cerro.", ctx);
            case LIMITE_SUPERADO, BILLETERA_NO_OPERATIVA, SIN_CUENTA_CONTABLE ->
                throw new ErrorDeNegocio(
                        CodigoError.de(10, 5),
                        "Recibimos el pago, pero no se pudo sumar al saldo. Tesoreria lo esta revisando.");
        };
    }

    private CU10RecargarSaldo.SalidaAcreditacion montoDistinto(
            Orden orden, Confirmacion confirmacion, ContextoSesion ctx) {
        return discrepancia(
                orden,
                Tipo.MONTO_DISTINTO,
                huellaDe(confirmacion),
                Optional.of(confirmacion.monto()),
                "El proveedor informa un importe distinto del de la orden.",
                ctx);
    }

    private CU10RecargarSaldo.SalidaAcreditacion contradiccion(
            Orden orden, Confirmacion confirmacion, String detalle, ContextoSesion ctx) {
        return discrepancia(orden, Tipo.ESTADO_CONTRADICTORIO, huellaDe(confirmacion), Optional.empty(), detalle, ctx);
    }

    /** Registra la evidencia (sin tocar saldos) y rechaza la confirmacion. Siempre lanza. */
    private CU10RecargarSaldo.SalidaAcreditacion discrepancia(
            Orden orden, Tipo tipo, String huella, Optional<Dinero> informado, String detalle, ContextoSesion ctx) {
        discrepancias.registrar(
                new EntradaDiscrepancia(
                        REFERENCIA, orden.id(), tipo, Optional.of(orden.bruto()), informado, detalle, huella),
                ctx);
        throw new ErrorDeNegocio(
                CodigoError.de(10, 5), "La recarga no tiene una confirmacion valida por el importe esperado.");
    }

    private static String huellaDe(Confirmacion c) {
        String material = c.referencia() + "|" + c.transaccionProveedor() + "|" + c.monto() + "|" + c.estado();
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
