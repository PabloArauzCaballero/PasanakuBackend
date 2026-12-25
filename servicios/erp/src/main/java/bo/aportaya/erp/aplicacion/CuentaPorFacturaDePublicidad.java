package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.infraestructura.CobranzasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-114 → CU-104 · la factura de publicidad se vuelve una cuenta por cobrar. {@code publicidad} emite el hecho por su
 * outbox y {@code erp}, dueno de la cuenta, la abre: ninguno escribe la base del otro.
 *
 * <p><b>Una cuenta por factura</b>: ademas del id del mensaje, la factura misma se marca en {@code evento_consumido}, cuya
 * clave es unica. La misma factura en otro mensaje, o en dos a la vez, no abre una segunda.
 *
 * <p>El asiento del ingreso NO nace aca: nace al cobrar (CU-104). El plazo de vencimiento no tiene valor por omision: lo
 * decide Contabilidad y, sin el, el consumidor no arranca.
 */
@Service
@ConditionalOnProperty(name = CuentaPorFacturaDePublicidad.INTERRUPTOR, havingValue = "true")
public class CuentaPorFacturaDePublicidad {

    public static final String INTERRUPTOR = "aportaya.erp.facturas-de-publicidad.habilitado";
    static final String ORIGEN = "FACTURA_PUBLICIDAD";
    static final String CONSUMIDOR = "erp.factura_publicidad_generada";
    /** Marca por factura (id = facturaPublicidadId). */
    static final String MARCA_FACTURA = "erp.cuenta_de_factura_publicidad";

    private final Datos datos;
    private final CobranzasRepositorio cobranzas;
    private final CU104CobrarCuenta cuentas;
    private final Consumidos consumidos;
    private final Reloj reloj;
    private final int diasDeVencimiento;

    public CuentaPorFacturaDePublicidad(
            Datos datos,
            CobranzasRepositorio cobranzas,
            CU104CobrarCuenta cuentas,
            Reloj reloj,
            @Value("${aportaya.esquema}") String esquema,
            @Value("${aportaya.erp.facturas-de-publicidad.dias-de-vencimiento}") int diasDeVencimiento) {
        if (diasDeVencimiento < 0) {
            throw new IllegalArgumentException("El plazo de vencimiento no puede ser negativo");
        }
        this.datos = datos;
        this.cobranzas = cobranzas;
        this.cuentas = cuentas;
        this.consumidos = new Consumidos(esquema);
        this.reloj = reloj;
        this.diasDeVencimiento = diasDeVencimiento;
    }

    @Transactional
    public Resultado abrir(FacturaGenerada factura, ContextoSesion ctx) {
        boolean corresponde = datos.conContexto(
                ctx,
                dsl -> consumidos.registrar(dsl, factura.eventoId(), CONSUMIDOR)
                        && consumidos.registrar(dsl, factura.facturaId(), MARCA_FACTURA)
                        && !factura.conCuentaPorCobrar()
                        && !cobranzas.tieneCuenta(dsl, ORIGEN, factura.facturaId()));
        if (!corresponde) {
            return Resultado.YA_TIENE_CUENTA;
        }
        // El tercero va vacio: publicidad y erp todavia no comparten la identidad comercial del anunciante.
        cuentas.abrir(
                new EntradaCuenta(
                        ORIGEN,
                        factura.facturaId(),
                        null,
                        factura.monto(),
                        factura.moneda().name(),
                        reloj.ahora().atZone(Reloj.ZONA).toLocalDate().plusDays(diasDeVencimiento)),
                ctx);
        return Resultado.ABIERTA;
    }

    public enum Resultado {
        ABIERTA,
        YA_TIENE_CUENTA
    }

    public record FacturaGenerada(
            UUID eventoId, UUID facturaId, BigDecimal monto, Moneda moneda, boolean conCuentaPorCobrar) {}
}
