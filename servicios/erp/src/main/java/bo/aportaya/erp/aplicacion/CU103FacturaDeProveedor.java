package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.dominio.ImporteDeCompra;
import bo.aportaya.erp.infraestructura.ComprasRepositorio;
import bo.aportaya.erp.infraestructura.OrdenesDeCompraRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PresupuestoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-103 · Registrar y pagar una factura de proveedor.
 *
 * <p>**Quien aprueba no paga** (R-CTB-05). Es el control mas viejo de la contabilidad y
 * sigue siendo el que mas fraude interno evita: una sola persona que aprueba y paga
 * puede inventarse un proveedor, aprobarle una factura y transferirse la plata sin que
 * nadie mire dos veces. Lo verifica {@code fn_ctb_segregacion_pago} en la base, y lo
 * comprueba antes este caso de uso para poder explicarlo.
 *
 * <p>**El saldo nunca queda negativo** (R-CTB-04). La factura se lee con {@code FOR
 * UPDATE}: sin bloquear, dos pagos simultaneos leen el mismo monto pagado y los dos
 * pasan. La base lo atraparia despues, pero para entonces el error ya salio del sistema
 * como dos transferencias.
 */
@Service
public class CU103FacturaDeProveedor {

    private final Datos datos;
    private final ComprasRepositorio compras;
    private final OrdenesDeCompraRepositorio ordenes;
    private final PeriodoRepositorio periodos;
    private final PresupuestoRepositorio presupuestos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU103FacturaDeProveedor(
            Datos datos,
            ComprasRepositorio compras,
            OrdenesDeCompraRepositorio ordenes,
            PeriodoRepositorio periodos,
            PresupuestoRepositorio presupuestos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.compras = compras;
        this.ordenes = ordenes;
        this.periodos = periodos;
        this.presupuestos = presupuestos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaFactura registrar(EntradaFactura entrada, ContextoSesion ctx) {
        // R-CTB-15: la aprueba otra persona, con aprobarFacturaDeProveedor.
        if (entrada.aprobar()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 8),
                    "Quien carga una factura no la aprueba: la tiene que aprobar otra persona.");
        }
        ImporteDeCompra.motivoDeRechazo(entrada.monto(), entrada.moneda()).ifPresent(motivo -> {
            throw new ErrorDeNegocio(CodigoError.de(103, 10), motivo);
        });
        if (entrada.ivaDeclarado() != null
                && (entrada.ivaDeclarado().signum() < 0
                        || entrada.ivaDeclarado().compareTo(entrada.monto()) >= 0
                        || entrada.ivaDeclarado().stripTrailingZeros().scale() > 2)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 13),
                    "El IVA que dice la factura va con dos decimales y es menor que su total.");
        }
        if (entrada.vencimiento().isBefore(entrada.emision())) {
            throw new ErrorDeNegocio(CodigoError.de(103, 3), "Una factura no puede vencer antes de emitirse.");
        }

        return datos.conContexto(ctx, dsl -> {
            var tercero = compras.terceroPorId(dsl, entrada.terceroId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(103, 3), "Ese proveedor no existe."));
            if (!"ACTIVO".equals(tercero.estado())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(103, 3),
                        "El proveedor esta " + tercero.estado() + ": no se le registran facturas.");
            }

            if (entrada.ordenCompraId() != null) {
                TopeDeLaOrden.comprobar(ordenes, dsl, entrada);
            }

            // R-CTB-01: la de un mes cerrado se carga igual, con su fecha, y cuenta en el mes abierto que le sigue.
            var periodo = MesDondeAsentar.de(periodos, dsl, entrada.emision());

            UUID id;
            try {
                id = compras.registrarFactura(
                        dsl,
                        entrada.terceroId(),
                        entrada.ordenCompraId(),
                        entrada.centroCostoId(),
                        entrada.numeroFactura(),
                        entrada.emision(),
                        entrada.vencimiento(),
                        entrada.monto(),
                        entrada.moneda(),
                        ctx.usuarioId(),
                        compras.anuladaConElNumero(dsl, entrada.terceroId(), entrada.numeroFactura())
                                .orElse(null),
                        entrada.cuentaGastoId(),
                        entrada.ivaDeclarado());
            } catch (org.jooq.exception.IntegrityConstraintViolationException
                    | org.springframework.dao.DataIntegrityViolationException e) {
                if (String.valueOf(e.getMessage()).contains("fk_factura_proveedor_cuenta_gasto_id")) {
                    throw new ErrorDeNegocio(CodigoError.de(103, 3), "Esa cuenta de gasto no existe.");
                }
                // uq_factura_proveedor_numero: la misma factura cargada dos veces se
                // paga dos veces.
                throw new ErrorDeNegocio(
                        CodigoError.de(103, 3),
                        "Ese proveedor ya tiene registrada la factura " + entrada.numeroFactura() + ".");
            }

            // La ejecucion presupuestaria sube con la factura: si no hay partida para
            // esa cuenta y ese periodo, no se bloquea nada — un olvido de planificacion
            // no puede parar una compra ya hecha.
            boolean imputada = periodo.isPresent()
                    && entrada.cuentaGastoId() != null
                    && entrada.centroCostoId() != null
                    && presupuestos.imputar(
                            dsl,
                            id,
                            entrada.centroCostoId(),
                            entrada.cuentaGastoId(),
                            periodo.get().id(),
                            entrada.monto(),
                            entrada.moneda());

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.factura_proveedor_registrada",
                            "factura_proveedor",
                            id,
                            Map.of(
                                    "numeroFactura", entrada.numeroFactura(),
                                    "monto", entrada.monto().toPlainString(),
                                    "vencimiento", entrada.vencimiento().toString(),
                                    "imputadaAPresupuesto", Boolean.toString(imputada)),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaFactura(id, "REGISTRADA", entrada.monto(), BigDecimal.ZERO, entrada.monto());
        });
    }

    /**
     * El pago de una factura aprobada ({@link CU103AprobarFactura}).
     *
     * <p>**Quien autoriza el pago lo dicta el token, no el cuerpo.** El autorizante es
     * {@code ctx.usuarioId()}, el sujeto autenticado de la peticion: si lo mandara el
     * cliente, quien aprobo la factura solo tendria que escribir otro identificador para
     * saltarse R-CTB-05. Por eso {@link EntradaPago} no lo trae y el contrato lo rechaza.
     *
     * <p>**El mismo pago, repetido, es el mismo pago** (R-CTB-11, regla 91.1.4). La clave
     * de idempotencia se ampara en la factura: el reintento con la misma clave y el mismo
     * pago devuelve lo que devolvio el original (la factura tal como quedo al registrarse
     * ese pago) sin escribir una fila ni un evento mas; con la misma clave y OTRO pago
     * (otro monto, otra forma, otro autorizante) se rechaza, porque responder con el pago
     * viejo le haria creer al cliente que el nuevo se hizo. La fila de la factura esta
     * bloqueada (candado por factura), asi que dos reintentos simultaneos se serializan: el
     * segundo ya ve el pago del primero. El {@code UNIQUE} de la base es la red de abajo.
     */
    @Transactional
    public SalidaFactura pagar(EntradaPago entrada, ContextoSesion ctx) {

        return datos.conContexto(ctx, dsl -> {
            var factura = compras.facturaBloqueada(dsl, entrada.facturaId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(103, 3), "Esa factura no existe."));

            var previo = compras.pagoPorClave(dsl, entrada.facturaId(), entrada.claveIdempotencia());
            if (previo.isPresent()) {
                return ReintentoDePago.responder(compras, dsl, previo.get(), entrada, factura, ctx);
            }

            // Despues del candado: el orden de las fechas es el orden en que entraron, y el reintento contesta lo
            // mismo.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            UUID autorizadoPor = ctx.usuarioId();
            ControlesDelPago.comprobar(compras, dsl, factura, entrada, autorizadoPor);
            BigDecimal pagadoNuevo = factura.montoPagado().add(entrada.monto());

            UUID pagoId = compras.pagar(
                    dsl,
                    entrada.facturaId(),
                    entrada.monto(),
                    entrada.moneda(),
                    entrada.formaPago(),
                    entrada.numeroComprobante(),
                    autorizadoPor,
                    entrada.claveIdempotencia(),
                    ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "erp.pago_a_proveedor_registrado",
                            "pago_a_proveedor",
                            pagoId,
                            Map.of(
                                    "facturaId", entrada.facturaId().toString(),
                                    "monto", entrada.monto().toPlainString(),
                                    "saldoPendiente",
                                            factura.monto()
                                                    .subtract(pagadoNuevo)
                                                    .toPlainString(),
                                    "autorizadoPor", autorizadoPor.toString()),
                            UUID.fromString(ctx.traza().id())));

            InformarAlLibro.informar(
                    outbox,
                    dsl,
                    HechoContable.pagoRegistrado(
                            pagoId,
                            ahora.atZoneSameInstant(Reloj.ZONA).toLocalDate(),
                            entrada.moneda(),
                            entrada.monto()),
                    ctx);

            return new SalidaFactura(
                    entrada.facturaId(),
                    pagadoNuevo.compareTo(factura.monto()) >= 0 ? "PAGADA" : "PAGADA_PARCIAL",
                    factura.monto(),
                    pagadoNuevo,
                    factura.monto().subtract(pagadoNuevo));
        });
    }

    public record EntradaFactura(
            UUID terceroId,
            UUID ordenCompraId,
            UUID centroCostoId,
            String numeroFactura,
            LocalDate emision,
            LocalDate vencimiento,
            BigDecimal monto,
            String moneda,
            UUID cuentaGastoId,
            boolean aprobar,
            BigDecimal ivaDeclarado) {

        /** Sin IVA declarado. */
        public EntradaFactura(
                UUID terceroId,
                UUID ordenCompraId,
                UUID centroCostoId,
                String numeroFactura,
                LocalDate emision,
                LocalDate vencimiento,
                BigDecimal monto,
                String moneda,
                UUID cuentaGastoId,
                boolean aprobar) {
            this(
                    terceroId,
                    ordenCompraId,
                    centroCostoId,
                    numeroFactura,
                    emision,
                    vencimiento,
                    monto,
                    moneda,
                    cuentaGastoId,
                    aprobar,
                    null);
        }
    }

    /**
     * El pago. {@code claveIdempotencia} es la cabecera {@code Idempotency-Key} y no es
     * opcional: un pago de dinero reintentable sin clave se duplica (regla 91.1.4).
     */
    public record EntradaPago(
            UUID facturaId,
            BigDecimal monto,
            String moneda,
            String formaPago,
            String numeroComprobante,
            UUID claveIdempotencia) {

        public EntradaPago {
            Objects.requireNonNull(claveIdempotencia, "el pago exige su clave de idempotencia");
        }
    }

    public record SalidaFactura(
            UUID facturaId,
            String estado,
            BigDecimal monto,
            BigDecimal montoPagado,
            BigDecimal saldoPendiente,
            boolean esperaSegundaAprobacion) {

        public SalidaFactura(
                UUID facturaId, String estado, BigDecimal monto, BigDecimal montoPagado, BigDecimal saldoPendiente) {
            this(facturaId, estado, monto, montoPagado, saldoPendiente, false);
        }
    }
}
