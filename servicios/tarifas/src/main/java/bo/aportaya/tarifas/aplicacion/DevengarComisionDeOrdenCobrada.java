package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaCobro;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo;
import bo.aportaya.tarifas.infraestructura.CotizacionRepositorio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S8.M3 · la comision de Pasanaku que viajo en el QR de un aporte, devengada y asentada APARTE del pozo.
 *
 * <p>Consume {@code aportes.comision_de_orden_cobrada}: `aportes` lo deja en su outbox en la MISMA transaccion en que la
 * pasarela confirma el pago de la orden ({@code contratos/pactos/aportes-tarifas-comision-cobrada.json}). Aca se hace lo que
 * CU-31 ya sabe hacer ({@link CU31DevengarComision}): se devenga contra la cotizacion que la persona vio (queda
 * {@code tarifas.comision_devengada} con su asiento propuesto, que registra `nucleo-financiero` una sola vez) y se anota el
 * cobro, porque la plata ya entro con el QR.
 *
 * <ul>
 *   <li><b>Una sola vez</b>: la marca de {@code evento_consumido} y las filas van en la MISMA transaccion (un reintento del
 *       broker no escribe nada) y el devengo lleva la clave {@code orden:<ordenId>:comision}: el mismo hecho por otro
 *       evento tampoco devenga dos veces.
 *   <li><b>Sin importes inventados</b>: el monto del evento tiene que ser exactamente el de la cotizacion que `tarifas`
 *       emitio y en su moneda; si no coincide, el evento se RECHAZA (no se devenga ni se asienta nada, queda para una persona).
 *   <li><b>Sin descuentos ni exenciones</b> (D21): el devengo entra con descuento cero.
 * </ul>
 */
@Service
public class DevengarComisionDeOrdenCobrada {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "tarifas.devengar-comision-de-orden-cobrada";

    /** El cobro llego dentro del QR del aporte: la via de cobro del catalogo mas cercana (OBLIGACION_DE_APORTE). */
    static final String FORMA_DE_COBRO = "OBLIGACION_DE_APORTE";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000f8");

    public enum Resultado {
        DEVENGADA,
        YA_DEVENGADA,
        DUPLICADO
    }

    /** Lo que {@code aportes.comision_de_orden_cobrada} aporta: el pago, la cotizacion, el importe y el momento. */
    public record OrdenCobrada(
            UUID eventoId,
            UUID correlationId,
            UUID ordenId,
            UUID pagoId,
            UUID grupoId,
            UUID usuarioId,
            UUID cotizacionId,
            Dinero monto,
            OffsetDateTime cobradoEn) {}

    private final Datos datos;
    private final CotizacionRepositorio cotizaciones;
    private final CU31DevengarComision devengo;
    private final Consumidos consumidos = new Consumidos("tarifas");

    public DevengarComisionDeOrdenCobrada(
            Datos datos, CotizacionRepositorio cotizaciones, CU31DevengarComision devengo) {
        this.datos = datos;
        this.cotizaciones = cotizaciones;
        this.devengo = devengo;
    }

    @Transactional
    public Resultado procesar(OrdenCobrada orden) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(orden.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, orden.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var cotizacion = cotizaciones
                    .ver(dsl, orden.cotizacionId())
                    .orElseThrow(() -> new IllegalStateException("La cotizacion " + orden.cotizacionId()
                            + " de la orden " + orden.ordenId() + " no existe."));
            if (!cotizacion.montoTotal().equals(orden.monto())) {
                throw new IllegalStateException("El importe de la orden " + orden.ordenId()
                        + " no es el de la cotizacion " + orden.cotizacionId() + ": no se devenga.");
            }
            var devengado = devengo.devengar(
                    new EntradaDevengo(
                            "orden:" + orden.ordenId() + ":comision",
                            cotizacion.id(),
                            cotizacion.tarifarioId(),
                            "PAGO",
                            orden.pagoId(),
                            orden.usuarioId(),
                            Optional.ofNullable(orden.grupoId()),
                            Dinero.cero(orden.monto().moneda()),
                            false,
                            Optional.of(orden.cobradoEn())),
                    ctx);
            if (!devengado.esNuevo()) {
                return Resultado.YA_DEVENGADA;
            }
            devengo.anotarCobro(new EntradaCobro(devengado.devengoId(), FORMA_DE_COBRO, true, null), ctx);
            return Resultado.DEVENGADA;
        });
    }
}
