package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.dominio.PeriodoContable;
import bo.aportaya.tarifas.infraestructura.LiquidacionRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-35 · Cerrar la liquidacion mensual de ingresos.
 *
 * <p>Un resultado mensual **reproducible desde los devengos**, no desde una planilla
 * aparte. La planilla aparte es como se termina discutiendo cual de los dos numeros es
 * el bueno.
 *
 * <p>Los tres datos que este servicio no puede saber —dias sin cerrar, excepciones
 * abiertas y saldo del mayor— **entran como parametros**: los dias y el mayor son de
 * {@code nucleo_financiero} y las excepciones de {@code aportes}, y este servicio no
 * lee esos esquemas (invariante 11). Quien dispara el cierre los trae resueltos.
 */
@Service
public class CU35CerrarLiquidacion {

    private final Datos datos;
    private final LiquidacionRepositorio liquidaciones;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU35CerrarLiquidacion(Datos datos, LiquidacionRepositorio liquidaciones, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.liquidaciones = liquidaciones;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public SalidaLiquidacion cerrar(EntradaLiquidacion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var periodo = new PeriodoContable(entrada.periodo());

        return datos.conContexto(ctx, dsl -> {
            // AP-CU35-04: el mes ya cerrado devuelve lo que hay. No es un error: el
            // planificador reintenta, y volver a cerrar duplicaria el asiento de cierre.
            var existente = liquidaciones.delPeriodo(dsl, periodo.valor());
            if (existente.isPresent()) {
                var previa = existente.get();
                return new SalidaLiquidacion(
                        previa.id(),
                        periodo.valor(),
                        previa.totalCobrado(),
                        previa.ingresoNeto(),
                        previa.moneda(),
                        true,
                        true,
                        null);
            }

            // AP-CU35-01: la liquidacion mensual se apoya en dias cuadrados, no los
            // reemplaza. Cerrar el mes con dias abiertos es firmar un total del que
            // faltan pedazos.
            if (entrada.diasSinCerrar() > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(35, 1),
                        "Quedan " + entrada.diasSinCerrar() + " dia(s) sin cerrar en " + periodo.valor() + ".");
            }
            // AP-CU35-02.
            if (entrada.excepcionesAbiertas() > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(35, 2),
                        "Quedan " + entrada.excepcionesAbiertas() + " excepcion(es) de conciliacion sin resolver.");
            }

            // R7-25: monedas, totales y costo de proveedores salen de UNA sentencia (una sola foto del mes). Leidos
            // por separado, un costo en otra moneda confirmado entre lecturas entraba en una suma y no en el control.
            var consolidado = liquidaciones.consolidar(dsl, periodo.valor());

            // AP-CU35-06 · regla 91.1.2: no se suman importes de monedas distintas. Un mes con devengos, cobros o
            // costos en mas de una moneda no tiene UN total: se rechaza sin escribir nada (ni liquidacion ni evento:
            // el periodo queda sin cerrar y el mismo pedido se puede repetir). Que hacer con ese mes es
            // DECISION_REQUIRED (R7-22, 2026-12-02): no se liquida por moneda ni se convierte hasta que negocio lo
            // decida. El detalle lleva el periodo y las monedas encontradas para que el operador lo vea; el manejador
            // global deja la linea en la bitacora con su trazaId (precedente AP-CU51-07 en nucleo-financiero).
            var monedas = consolidado.monedas();
            if (monedas.size() > 1) {
                throw new ErrorDeNegocio(
                        CodigoError.de(35, 6),
                        "El mes " + periodo.valor() + " trae importes en mas de una moneda ("
                                + String.join(", ", monedas) + "): no se suman monedas distintas.",
                        Map.of("periodo", periodo.valor(), "monedas", monedas));
            }

            // El saldo del mayor llega con su moneda opcional (contrato 1.1.0). Si el mes tuvo movimientos y la
            // moneda del saldo es otra, comparar los numeros no dice nada: 400 AP-VAL-01, antes de escribir.
            if (entrada.moneda() != null
                    && consolidado.moneda() != null
                    && !entrada.moneda().equals(consolidado.moneda())) {
                throw new MonedaQueNoCoincide(
                        "moneda",
                        "La moneda del saldo (" + entrada.moneda() + ") no es la del consolidado del mes ("
                                + consolidado.moneda() + ").");
            }
            BigDecimal costoProveedores = consolidado.costoProveedores();

            // AP-CU35-03: si la liquidacion no coincide con el mayor, NO se cierra. El
            // mes queda abierto con su hallazgo: un cierre que no cuadra es un cierre
            // que alguien va a tener que explicar sin datos.
            boolean cuadra = consolidado.cobrado().compareTo(entrada.saldoDeLaCuentaDeIngresos()) == 0;
            if (!cuadra) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "tarifas.liquidacion_descuadrada",
                                "liquidacion_ingresos",
                                UUID.nameUUIDFromBytes(
                                        periodo.valor().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                                conMoneda(
                                        Map.of(
                                                "periodo", periodo.valor(),
                                                "cobrado", consolidado.cobrado().toPlainString(),
                                                "mayor",
                                                        entrada.saldoDeLaCuentaDeIngresos()
                                                                .toPlainString()),
                                        consolidado.moneda()),
                                UUID.fromString(ctx.traza().id())));
                throw new ErrorDeNegocio(
                        CodigoError.de(35, 3),
                        "La liquidacion no cuadra contra el mayor: cobrado " + consolidado.cobrado() + " contra "
                                + entrada.saldoDeLaCuentaDeIngresos() + ".");
            }

            UUID liquidacionId = liquidaciones.cerrar(
                    dsl,
                    periodo.valor(),
                    periodo.primerDia(),
                    periodo.ultimoDia(),
                    consolidado,
                    "CERRADA",
                    ctx.usuarioId(),
                    ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "tarifas.liquidacion_cerrada",
                            "liquidacion_ingresos",
                            liquidacionId,
                            conMoneda(
                                    Map.of(
                                            "periodo", periodo.valor(),
                                            "totalCobrado",
                                                    consolidado.cobrado().toPlainString(),
                                            "totalDevengado",
                                                    consolidado.devengado().toPlainString(),
                                            "operaciones", Integer.toString(consolidado.operaciones())),
                                    consolidado.moneda()),
                            UUID.fromString(ctx.traza().id())));

            BigDecimal ingresoNeto = consolidado
                    .cobrado()
                    .subtract(consolidado.devuelto())
                    .subtract(consolidado.impuestos())
                    .subtract(costoProveedores);

            return new SalidaLiquidacion(
                    liquidacionId,
                    periodo.valor(),
                    consolidado.cobrado(),
                    ingresoNeto,
                    consolidado.moneda(),
                    true,
                    false,
                    consolidado);
        });
    }

    /**
     * Regla 91.1.2: el evento que lleva importes lleva su moneda. Se agrega la clave (aditivo para el consumidor) solo
     * si el mes tuvo movimientos; en un mes vacio no hay moneda que decir y no se inventa.
     */
    private static Map<String, Object> conMoneda(Map<String, Object> carga, String moneda) {
        if (moneda == null) {
            return carga;
        }
        var conMoneda = new java.util.LinkedHashMap<String, Object>(carga);
        conMoneda.put("moneda", moneda);
        return conMoneda;
    }

    /** {@code moneda} es la del saldo del mayor: opcional (contrato 1.1.0). */
    public record EntradaLiquidacion(
            String periodo,
            int diasSinCerrar,
            int excepcionesAbiertas,
            BigDecimal saldoDeLaCuentaDeIngresos,
            String moneda) {

        /** Sin la moneda del saldo: se compara solo el numero, como en el contrato 1.0.0. */
        public EntradaLiquidacion(
                String periodo, int diasSinCerrar, int excepcionesAbiertas, BigDecimal saldoDeLaCuentaDeIngresos) {
            this(periodo, diasSinCerrar, excepcionesAbiertas, saldoDeLaCuentaDeIngresos, null);
        }
    }

    /** {@code moneda}: la unica del mes; null si no tuvo movimientos o la liquidacion es anterior a la columna. */
    public record SalidaLiquidacion(
            UUID liquidacionId,
            String periodo,
            BigDecimal totalCobrado,
            BigDecimal ingresoNeto,
            String moneda,
            boolean cuadraContraMayor,
            boolean yaExistia,
            LiquidacionRepositorio.Consolidado consolidado) {}
}
