package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.ComprasRepositorio;
import bo.aportaya.erp.infraestructura.FacturaBloqueada;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-103 · Aprobar una factura de proveedor. La aprueba otra persona que quien la cargo, pidio su orden o dio de alta al
 * proveedor (R-CTB-15): se compara contra la persona del token, aunque reuna los dos permisos, y la base lo repite. Recien
 * aprobada la factura es una deuda de la empresa, asi que aca nace su hecho contable. Desde el tope hace falta otra firma
 * (R-CTB-55): la deuda y su hecho nacen con ella.
 */
@Service
public class CU103AprobarFactura {

    private final Datos datos;
    private final ComprasRepositorio compras;
    private final PeriodoRepositorio periodos;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU103AprobarFactura(
            Datos datos, ComprasRepositorio compras, PeriodoRepositorio periodos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.compras = compras;
        this.periodos = periodos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaFactura aprobar(UUID facturaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // Bajo el candado de la factura: dos aprobaciones a la vez se evaluan una detras de otra.
            var factura = compras.facturaBloqueada(dsl, facturaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(103, 3), "Esa factura no existe."));
            if (factura.conAnulacion()) {
                throw RechazoDeAnulacion.ANULADO.error();
            }
            var personas = factura.personas();
            if (personas.aprobo() != null || !"REGISTRADA".equals(factura.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(103, 8), "Esa factura ya no espera aprobacion.");
            }
            ControlesDelPago.exigirQueConsten(personas);
            UUID aprueba = ctx.usuarioId();
            if (aprueba.equals(personas.cargo())
                    || aprueba.equals(personas.pidioLaOrden())
                    || aprueba.equals(personas.dioDeAltaAlProveedor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(103, 8),
                        "La aprueba otra persona que quien cargo la factura, pidio la compra o dio de alta al proveedor.");
            }
            // Si no hay mes abierto, aprobarla dejaria una deuda que el libro no puede asentar.
            MesDondeAsentar.de(periodos, dsl, factura.emision());
            compras.aprobar(dsl, facturaId, aprueba, reloj.ahora().atOffset(ZoneOffset.UTC));
            if (compras.esperaSegunda(dsl, facturaId)) {
                // R-CTB-55: todavia no es deuda. El gasto va al libro con la otra firma.
                return new SalidaFactura(
                        facturaId, "REGISTRADA", factura.monto(), BigDecimal.ZERO, factura.monto(), true);
            }
            return aprobada(dsl, factura, ctx);
        });
    }

    /** R-CTB-55 · la otra firma de una compra que llega al tope, de alguien que no intervino antes en ella. */
    @Transactional
    public SalidaFactura aprobarOtraVez(UUID facturaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var factura = compras.facturaBloqueada(dsl, facturaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(103, 3), "Esa factura no existe."));
            if (factura.conAnulacion()) {
                throw RechazoDeAnulacion.ANULADO.error();
            }
            if (ctx.usuarioId().equals(factura.personas().dioLaSegunda())) {
                // El mismo pedido repetido, por ejemplo porque se corto la red: ya esta hecho y no se informa otra vez.
                return yaAprobada(factura);
            }
            if (!factura.esperaSegunda()) {
                throw new ErrorDeNegocio(CodigoError.de(103, 8), "Esa factura no espera una segunda aprobacion.");
            }
            var personas = factura.personas();
            ControlesDelPago.exigirQueConsten(personas);
            UUID firma = ctx.usuarioId();
            if (firma.equals(personas.aprobo())
                    || firma.equals(personas.cargo())
                    || firma.equals(personas.pidioLaOrden())
                    || firma.equals(personas.dioDeAltaAlProveedor())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(103, 15),
                        "La segunda aprobacion la da alguien que no intervino antes en esta compra.");
            }
            MesDondeAsentar.de(periodos, dsl, factura.emision());
            compras.aprobarOtraVez(dsl, facturaId, firma, reloj.ahora().atOffset(ZoneOffset.UTC));
            return aprobada(dsl, factura, ctx);
        });
    }

    private static SalidaFactura yaAprobada(FacturaBloqueada factura) {
        BigDecimal saldo = factura.monto().subtract(factura.montoPagado());
        String estado =
                factura.montoPagado().signum() == 0 ? "APROBADA" : saldo.signum() > 0 ? "PAGADA_PARCIAL" : "PAGADA";
        return new SalidaFactura(factura.id(), estado, factura.monto(), factura.montoPagado(), saldo);
    }

    /** Aprobada del todo: recien aca es una deuda de la empresa y se informa al libro. */
    private SalidaFactura aprobada(DSLContext dsl, FacturaBloqueada factura, ContextoSesion ctx) {
        InformarAlLibro.informar(
                outbox,
                dsl,
                HechoContable.facturaAprobada(
                        factura.id(),
                        factura.emision(),
                        factura.moneda(),
                        factura.monto(),
                        factura.centroCostoId(),
                        factura.cuentaGastoId()),
                ctx);
        return new SalidaFactura(factura.id(), "APROBADA", factura.monto(), BigDecimal.ZERO, factura.monto());
    }
}
