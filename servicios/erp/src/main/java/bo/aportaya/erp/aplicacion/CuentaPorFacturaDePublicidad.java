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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-114 → CU-104 · la factura de publicidad se vuelve una cuenta por cobrar. {@code publicidad} emite el hecho por su
 * outbox y {@code erp}, dueno de la cuenta, la abre: ninguno escribe la base del otro.
 *
 * <p><b>Una cuenta por factura</b>: ademas del id del mensaje, la factura misma se marca en {@code evento_consumido}, cuya
 * clave es unica. La misma factura en otro mensaje, o en dos a la vez, no abre una segunda. Y si alguien la abrio a mano
 * (CU-104), el indice unico de la base (R-CTB-30) es el que decide: gana la primera, venga por donde venga.
 *
 * <p><b>Una cuenta que ya estaba solo vale si cobra lo mismo</b>: con otro importe u otra moneda el evento se rechaza y va a
 * la cola muerta, para que Contabilidad lo resuelva. Darla por buena perderia la deuda real sin que nadie se entere. El
 * cliente no se compara: el evento no lo trae.
 *
 * <p>Al abrirla se informa al libro, que asienta el ingreso (CU-104). El plazo de vencimiento no tiene valor por omision: lo
 * decide Contabilidad y, sin el, el consumidor no arranca.
 */
@Service
@ConditionalOnProperty(name = CuentaPorFacturaDePublicidad.INTERRUPTOR, havingValue = "true")
public class CuentaPorFacturaDePublicidad {

    public static final String INTERRUPTOR = "aportaya.erp.facturas-de-publicidad.habilitado";
    private static final Logger BITACORA = LoggerFactory.getLogger(CuentaPorFacturaDePublicidad.class);
    static final String ORIGEN = "FACTURA_PUBLICIDAD";
    static final String CONSUMIDOR = "erp.factura_publicidad_generada";
    /** Marca por factura (id = facturaPublicidadId). */
    static final String MARCA_FACTURA = "erp.cuenta_de_factura_publicidad";

    private final Datos datos;
    private final CU104CobrarCuenta cuentas;
    private final CobranzasRepositorio cobranzas;
    private final Consumidos consumidos;
    private final Reloj reloj;
    private final int diasDeVencimiento;

    public CuentaPorFacturaDePublicidad(
            Datos datos,
            CU104CobrarCuenta cuentas,
            CobranzasRepositorio cobranzas,
            Reloj reloj,
            @Value("${aportaya.esquema}") String esquema,
            @Value("${aportaya.erp.facturas-de-publicidad.dias-de-vencimiento}") int diasDeVencimiento) {
        if (diasDeVencimiento < 0) {
            throw new IllegalArgumentException("El plazo de vencimiento no puede ser negativo");
        }
        this.datos = datos;
        this.cuentas = cuentas;
        this.cobranzas = cobranzas;
        this.consumidos = new Consumidos(esquema);
        this.reloj = reloj;
        this.diasDeVencimiento = diasDeVencimiento;
    }

    @Transactional
    public Resultado abrir(FacturaGenerada factura, ContextoSesion ctx) {
        boolean corresponde = datos.conContexto(
                ctx,
                dsl -> consumidos.registrar(dsl, factura.eventoId(), CONSUMIDOR)
                        && consumidos.registrar(dsl, factura.facturaId(), MARCA_FACTURA));
        if (!corresponde) {
            return laQueYaEstaba(factura, ctx);
        }
        // El tercero va vacio: publicidad y erp todavia no comparten la identidad comercial del anunciante.
        var abierta = cuentas.abrirSiFalta(
                new EntradaCuenta(
                        ORIGEN,
                        factura.facturaId(),
                        null,
                        factura.monto(),
                        factura.moneda().name(),
                        reloj.ahora().atZone(Reloj.ZONA).toLocalDate().plusDays(diasDeVencimiento)),
                ctx);
        return abierta.isPresent() ? Resultado.ABIERTA : laQueYaEstaba(factura, ctx);
    }

    /** Lanza si la cuenta que ya estaba no cobra lo que dice la factura: la transaccion entera se deshace. */
    private Resultado laQueYaEstaba(FacturaGenerada factura, ContextoSesion ctx) {
        var cuenta = datos.conContexto(ctx, dsl -> cobranzas.importeDelOrigen(dsl, ORIGEN, factura.facturaId()))
                .orElseThrow(() -> new IllegalStateException(
                        "La factura %s figura atendida y no tiene cuenta".formatted(factura.facturaId())));
        if (cuenta.monto().compareTo(factura.monto()) != 0
                || !factura.moneda().name().equals(cuenta.moneda())) {
            BITACORA.error(
                    "diferencia: la cuenta por cobrar {} no coincide en importe o moneda con la factura de publicidad {}",
                    cuenta.cuentaId(),
                    factura.facturaId());
            throw new DiferenciaConLaCuenta(factura.facturaId(), cuenta.cuentaId());
        }
        return Resultado.YA_TIENE_CUENTA;
    }

    /** No es reintentable: va derecho a la cola muerta. Lleva identificadores, nunca importes. */
    public static final class DiferenciaConLaCuenta extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        DiferenciaConLaCuenta(UUID facturaId, UUID cuentaId) {
            super("La cuenta por cobrar %s no coincide con la factura de publicidad %s".formatted(cuentaId, facturaId));
        }
    }

    public enum Resultado {
        ABIERTA,
        YA_TIENE_CUENTA
    }

    public record FacturaGenerada(UUID eventoId, UUID facturaId, BigDecimal monto, Moneda moneda) {}
}
