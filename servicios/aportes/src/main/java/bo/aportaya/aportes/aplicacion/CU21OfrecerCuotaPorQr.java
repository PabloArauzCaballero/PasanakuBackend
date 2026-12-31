package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.dominio.VigenciaDeOrdenDeCobro;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.OrdenConClave;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-21, la cuota por QR externo: emite la orden de cobro del pendiente de una cuota propia. No cobra nada: la cuota se
 * acredita solo con el aviso firmado de la pasarela ({@link CU100RecibirWebhookPasarela}). Sin comision: la orden es la cuota.
 *
 * <p><b>Nace apagado</b> ({@code aportaya.aportes.cuota-por-qr.habilitado}). La vigencia no tiene valor por omision: es una
 * decision de negocio, y encendido sin ella el servicio no arranca.
 *
 * <p>Una sola orden vigente por cuota (R-BIL-65): repetir el pedido, con la misma clave o con otra, devuelve la misma mientras
 * no venza y la cuota se siga pudiendo pagar por ese importe. La pasarela se llama fuera de la transaccion (invariante 6).
 */
@Service
public class CU21OfrecerCuotaPorQr {

    /** {@code contenidoQr} vacio: la orden ya no admite pagos y no hay nada que mostrar. */
    public record Ofrecida(
            UUID ordenCobroId,
            Dinero monto,
            String estado,
            OffsetDateTime expiraEn,
            String referencia,
            Optional<String> contenidoQr,
            boolean esDePrueba,
            boolean esNueva) {}

    private record Plan(Dinero monto, Optional<OrdenConClave> previa, UUID proveedorId) {}

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final OrdenCobroRepositorio ordenes;
    private final ProveedorPagoRepositorio proveedores;
    private final CU21EmitirOrdenDeCobro emision;
    private final PasarelaDePagos pasarela;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final Optional<Duration> vigencia;
    private final String proveedorCodigo;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public CU21OfrecerCuotaPorQr(
            Datos datos,
            ObligacionRepositorio obligaciones,
            OrdenCobroRepositorio ordenes,
            ProveedorPagoRepositorio proveedores,
            CU21EmitirOrdenDeCobro emision,
            PasarelaDePagos pasarela,
            Reloj reloj,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.aportes.cuota-por-qr.habilitado}") boolean habilitado,
            @Value("${aportaya.aportes.cuota-por-qr.vigencia}") String vigencia,
            @Value("${aportaya.aportes.pasarela.proveedor-codigo}") String proveedorCodigo) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.ordenes = ordenes;
        this.proveedores = proveedores;
        this.emision = emision;
        this.pasarela = pasarela;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
        this.vigencia = habilitado ? Optional.of(vigenciaExigida(vigencia)) : Optional.empty();
        this.proveedorCodigo = proveedorCodigo;
    }

    private static Duration vigenciaExigida(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalStateException(
                    "aportaya.aportes.cuota-por-qr.habilitado=true exige aportaya.aportes.cuota-por-qr.vigencia"
                            + " (CUOTA_POR_QR_VIGENCIA, por ejemplo PT30M): no tiene valor por omision.");
        }
        Duration duracion = Duration.parse(texto.trim());
        if (duracion.isZero() || duracion.isNegative()) {
            throw new IllegalStateException("aportaya.aportes.cuota-por-qr.vigencia debe ser positiva.");
        }
        return duracion;
    }

    public boolean encendido() {
        return vigencia.isPresent();
    }

    public void exigirEncendido() {
        if (!encendido()) {
            throw new ErrorDeNegocio(CodigoError.de(21, 21), "Pagar la cuota por QR todavia no esta disponible.");
        }
    }

    public Ofrecida ofrecer(String clave, UUID obligacionId, boolean periodoAbierto, ContextoSesion ctx) {
        exigirEncendido();
        Plan plan = transaccion.execute(
                t -> datos.conContexto(ctx, dsl -> planear(dsl, clave, obligacionId, periodoAbierto)));

        String claveDeLaOrden = plan.previa().map(OrdenConClave::clave).orElse(clave);
        if (plan.previa().isPresent() && !abierta(plan.previa().get())) {
            return salida(plan.previa().get(), Optional.empty(), false);
        }
        var delProveedor = abrirEnLaPasarela(obligacionId, claveDeLaOrden, plan.monto());

        var emitida = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            // Con la cuota bloqueada: el estado se valida en la misma transaccion que escribe, y dos pedidos van de a
            // uno.
            var cuota = obligaciones.bloquear(dsl, obligacionId).orElseThrow(CU21OfrecerCuotaPorQr::inexistente);
            var previa = previa(dsl, clave, cuota);
            if (previa.isPresent()) {
                revisarPrevia(dsl, previa.get(), cuota, periodoAbierto);
                return new Emitida(previa.get(), false);
            }
            Dinero pendiente = exigirPagable(dsl, cuota, periodoAbierto);
            exigirMismoImporte(plan.monto(), pendiente);
            emision.emitir(
                    new CU21EmitirOrdenDeCobro.Entrada(
                            obligacionId,
                            plan.proveedorId(),
                            pendiente,
                            delProveedor.referenciaProveedor(),
                            clave,
                            vigencia.orElseThrow(),
                            ctx.usuarioId()),
                    ctx);
            return new Emitida(ordenes.conClave(dsl, obligacionId, clave).orElseThrow(), true);
        }));

        OrdenConClave orden = emitida.orden();
        if (!abierta(orden)) {
            return salida(orden, Optional.empty(), false);
        }
        // Otro pedido gano la carrera con su clave: el QR es el de SU orden, no el que se abrio aca.
        var deLaOrden = orden.clave().equals(claveDeLaOrden)
                ? delProveedor
                : abrirEnLaPasarela(obligacionId, orden.clave(), plan.monto());
        return salida(orden, Optional.of(deLaOrden), emitida.nueva());
    }

    private record Emitida(OrdenConClave orden, boolean nueva) {}

    private Plan planear(DSLContext dsl, String clave, UUID obligacionId, boolean periodoAbierto) {
        var cuota = obligaciones.ver(dsl, obligacionId).orElseThrow(CU21OfrecerCuotaPorQr::inexistente);
        var proveedor = proveedores
                .activoConWebhook(dsl, proveedorCodigo)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(99, 4), "No hay como cobrar por QR ahora."));
        var previa = previa(dsl, clave, cuota);
        previa.ifPresent(p -> revisarPrevia(dsl, p, cuota, periodoAbierto));
        Dinero monto = previa.map(p ->
                        Dinero.de(p.orden().cuota(), cuota.saldo().pendiente().moneda()))
                .orElseGet(() -> exigirPagable(dsl, cuota, periodoAbierto));
        return new Plan(monto, previa, proveedor.id());
    }

    /** La orden de esta clave; si no hay, la vigente de la cuota por el mismo importe. */
    private Optional<OrdenConClave> previa(DSLContext dsl, String clave, Obligacion cuota) {
        Dinero pendiente = cuota.saldo().pendiente();
        return ordenes.conClave(dsl, cuota.id(), clave).or(() -> ordenes.abiertaDe(dsl, cuota.id(), ahora())
                .filter(o -> o.orden().cuota().compareTo(pendiente.monto()) == 0));
    }

    /**
     * Tener una orden no la vuelve pagable: salvo que ya este PAGADA, la cuota se valida de nuevo. La que se cerro porque
     * el pendiente cambio lo dice (AP-CU21-02): para lo que falta hay que pedir un QR nuevo.
     */
    private void revisarPrevia(DSLContext dsl, OrdenConClave previa, Obligacion cuota, boolean periodoAbierto) {
        if ("PAGADA".equals(previa.orden().estado())) {
            return;
        }
        Dinero pendiente = exigirPagable(dsl, cuota, periodoAbierto);
        if (abierta(previa) || "ANULADA".equals(previa.orden().estado())) {
            exigirMismoImporte(Dinero.de(previa.orden().cuota(), pendiente.moneda()), pendiente);
        }
    }

    private Dinero exigirPagable(DSLContext dsl, Obligacion cuota, boolean periodoAbierto) {
        Dinero pendiente = cuota.saldo().pendiente();
        if ("PAGADO".equals(cuota.estado())
                || "ANULADO".equals(cuota.estado())
                || pendiente.esCero()
                || pendiente.esNegativo()) {
            throw new ErrorDeNegocio(CodigoError.de(21, 1), "Esa cuota no tiene nada por pagar.");
        }
        if (!periodoAbierto && !"REPOSICION_COBERTURA".equals(cuota.tipo())) {
            throw new ErrorDeNegocio(CodigoError.de(21, 4), "El periodo ya se cerro.");
        }
        if (enProceso.hayEn(dsl, cuota.id())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 18),
                    "Ya hay un pago de esta cuota en proceso. Espera a que se confirme antes de pagarla por QR.");
        }
        return pendiente;
    }

    private static void exigirMismoImporte(Dinero deLaOrden, Dinero pendiente) {
        if (!deLaOrden.equals(pendiente)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 2),
                    "Lo que falta de la cuota cambio: pedi un QR nuevo. Falta " + pendiente + ".");
        }
    }

    private PasarelaDePagos.OrdenDeCobro abrirEnLaPasarela(UUID obligacionId, String clave, Dinero monto) {
        return pasarela.crearOrdenDeCobro(new PasarelaDePagos.SolicitudDeCobro(obligacionId + ":" + clave, monto));
    }

    private boolean abierta(OrdenConClave o) {
        return VigenciaDeOrdenDeCobro.aceptaPagos(
                o.orden().estado(), o.orden().expiraEn().toInstant(), reloj.ahora());
    }

    private Ofrecida salida(OrdenConClave o, Optional<PasarelaDePagos.OrdenDeCobro> delProveedor, boolean nueva) {
        var orden = o.orden();
        // Vencida sin que nadie la haya marcado: se dice vencida, no «GENERADA».
        String estado = !abierta(o) && VigenciaDeOrdenDeCobro.ESTADOS_ABIERTOS.contains(orden.estado())
                ? "EXPIRADA"
                : orden.estado();
        return new Ofrecida(
                orden.id(),
                Dinero.de(orden.monto(), bo.aportaya.plataforma.dominio.Moneda.valueOf(orden.moneda())),
                estado,
                orden.expiraEn(),
                orden.referenciaUnica(),
                delProveedor.map(PasarelaDePagos.OrdenDeCobro::contenidoQr),
                delProveedor.map(PasarelaDePagos.OrdenDeCobro::esDoble).orElse(false),
                nueva);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ErrorDeNegocio inexistente() {
        return new ErrorDeNegocio(CodigoError.de(21, 1), "Esa obligacion no existe.");
    }
}
