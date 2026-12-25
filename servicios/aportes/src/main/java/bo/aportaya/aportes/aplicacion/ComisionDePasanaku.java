package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que `aportes` necesita saber de `tarifas` para armar la orden de cobro de una cuota: cuanto cobra Pasanaku sobre esa
 * cuota (H3.S8.M3, D21). La comision es UN porcentaje sobre la cuota, sin descuentos ni exenciones, y se cobra en el mismo
 * QR como linea aparte: nunca se descuenta del pozo. Este servicio NO decide el porcentaje (es un parametro financiero,
 * regla 97.5.4): lo cotiza `tarifas`, que lo lee de su tarifario vigente.
 *
 * <p>El productor real es `tarifas`: {@code POST /comisiones/cotizaciones} ({@code cotizarComision}, CU-30, permiso
 * {@code BILLETERA_OPERAR}, pacto {@code contratos/pactos/aportes-tarifas-cotizar-comision.json}). La implementacion de
 * produccion es {@code ComisionDePasanakuPorHttp}, con tiempo maximo, circuit breaker y FALLO CERRADO: si `tarifas` no
 * contesta, no se emite la orden (nunca se cobra una comision inventada ni se la omite sin saberlo). Las pruebas de la
 * emision corren contra un doble de tres niveles; el adaptador, contra un servidor HTTP que habla el cuerpo del productor.
 */
public interface ComisionDePasanaku {

    /**
     * {@code empty} si tarifas no contesto, no tiene concepto o devolvio un cuerpo que no cuadra: quien pregunta no emite.
     *
     * @throws CotizacionEnProceso si otro pedido con la misma clave todavia no termino
     */
    Optional<Cotizacion> cotizar(Pedido pedido);

    /** `tarifas` esta atendiendo otro pedido con esta misma clave (409): en un momento va a estar. */
    class CotizacionEnProceso extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public CotizacionEnProceso() {
            super("Esa cotizacion se esta calculando en otro pedido", null, false, false);
        }
    }

    /**
     * @param periodoId el periodo de la cuota (la cotizacion queda referida a el)
     * @param grupoId si tiene tarifa congelada, manda el snapshot del grupo (R-TAR-07)
     * @param cuota lo que se aporta al pozo: la base de la comision
     * @param clave la clave de idempotencia de la cotizacion: la misma clave devuelve la misma cotizacion
     */
    record Pedido(UUID periodoId, UUID grupoId, Dinero cuota, String clave) {}

    /**
     * La cotizacion tal cual la afirma `tarifas`. {@code total} es la linea de comision del QR (comision mas impuesto,
     * lo que de verdad paga la persona); cuadra por construccion: un cuerpo cuyo total no es comision + impuesto, o con
     * monedas distintas o importes negativos, no es una cotizacion.
     */
    record Cotizacion(UUID cotizacionId, Dinero comision, Dinero impuesto, Dinero total, OffsetDateTime validaHasta) {

        public Cotizacion {
            if (cotizacionId == null || comision == null || impuesto == null || total == null || validaHasta == null) {
                throw new IllegalArgumentException("La cotizacion de comision esta incompleta.");
            }
            if (comision.moneda() != impuesto.moneda() || comision.moneda() != total.moneda()) {
                throw new IllegalArgumentException("La cotizacion de comision mezcla monedas.");
            }
            if (comision.esNegativo() || impuesto.esNegativo() || total.esNegativo()) {
                throw new IllegalArgumentException("La cotizacion de comision no admite importes negativos.");
            }
            if (!comision.mas(impuesto).equals(total)) {
                throw new IllegalArgumentException("El total de la cotizacion no es comision mas impuesto.");
            }
        }
    }
}
