package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.erp.infraestructura.ComprasRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-103 · Aprobar una factura de proveedor. La aprueba otra persona que quien la cargo, pidio su orden o dio de alta al
 * proveedor (R-CTB-15): se compara contra la persona del token, aunque reuna los dos permisos, y la base lo repite. Recien
 * aprobada la factura es una deuda de la empresa, asi que aca nace su hecho contable.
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
            exigirDondeAsentar(dsl, factura.emision());
            compras.aprobar(dsl, facturaId, aprueba, reloj.ahora().atOffset(ZoneOffset.UTC));
            InformarAlLibro.informar(
                    outbox,
                    dsl,
                    HechoContable.facturaAprobada(
                            facturaId, factura.emision(), factura.moneda(), factura.monto(), factura.centroCostoId()),
                    ctx);
            return new SalidaFactura(facturaId, "APROBADA", factura.monto(), BigDecimal.ZERO, factura.monto());
        });
    }

    /**
     * Si el mes de la emision ya cerro, la factura se asienta en el primer mes abierto que le sigue y cita su fecha: lo
     * sellado no cambia. Si no hay ninguno abierto, aprobarla dejaria una deuda que el libro no puede asentar.
     */
    private void exigirDondeAsentar(DSLContext dsl, LocalDate emision) {
        var delDocumento = periodos.periodoDeLaFecha(dsl, emision);
        if (delDocumento.isPresent()
                && !"ABIERTO".equals(delDocumento.get().estado())
                && !periodos.hayAbiertoDespuesDe(dsl, emision)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 12),
                    "El mes de la factura ya cerro y no hay otro abierto donde asentarla: falta abrir un periodo.");
        }
    }
}
