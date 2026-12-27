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

    /** Lanza AP-CU35-03 sin deshacer: hasta ahi solo se escribio el hallazgo, y deshacerlo lo borraba (CU-15 hace lo mismo). */
    @Transactional(noRollbackFor = NoCuadraContraElMayor.class)
    public SalidaLiquidacion cerrar(EntradaLiquidacion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var periodo = new PeriodoContable(entrada.periodo());

        // La moneda pedida es un codigo ISO-4217 del catalogo cerrado (Moneda) o no es moneda: 400 AP-VAL-01 en el
        // campo, antes de leer nada. El contrato HTTP ya lo filtra por enum; esto cubre a quien llame al caso de uso.
        if (entrada.moneda() != null && !esMonedaDelCatalogo(entrada.moneda())) {
            throw new MonedaQueNoCoincide("moneda", "La moneda pedida no es un codigo ISO-4217 del catalogo.");
        }

        return datos.conContexto(ctx, dsl -> {
            // R7-25: monedas, totales y costo de proveedores salen de UNA sentencia (una sola foto del mes). Leidos
            // por separado, un costo en otra moneda confirmado entre lecturas entraba en una suma y no en el control.
            // P-27: con `moneda`, los totales son solo de esa moneda; la lista de monedas del mes es siempre completa.
            var consolidado = liquidaciones.consolidar(dsl, periodo.valor(), entrada.moneda());
            var monedas = consolidado.monedas();

            // P-27 (Pablo, 2026-12-02, reemplaza el falla-cerrado de R7-22): un mes con dos monedas se liquida POR
            // SEPARADO, una liquidacion por moneda y sin tipo de cambio. El saldo del mayor llega en UNA moneda, asi
            // que un pedido sin `moneda` en un mes con varias no tiene contra que cuadrar: AP-CU35-06 con el periodo
            // y las monedas, sin escribir nada; el mismo pedido con cada `moneda` cierra cada liquidacion. El
            // manejador global deja la linea en la bitacora con su trazaId (precedente AP-CU51-07).
            if (entrada.moneda() == null && monedas.size() > 1) {
                throw new ErrorDeNegocio(
                        CodigoError.de(35, 6),
                        "El mes " + periodo.valor() + " trae importes en mas de una moneda ("
                                + String.join(", ", monedas)
                                + "): se cierra una liquidacion por moneda; indique la moneda del saldo.",
                        Map.of("periodo", periodo.valor(), "monedas", monedas));
            }

            // Una moneda que no esta entre las del mes (con movimientos) no tiene liquidacion: el saldo comparado
            // seria de otra cosa. 400 AP-VAL-01, antes de escribir.
            if (entrada.moneda() != null && !monedas.isEmpty() && !monedas.contains(entrada.moneda())) {
                throw new MonedaQueNoCoincide(
                        "moneda",
                        "La moneda del saldo (" + entrada.moneda() + ") no esta entre las del mes ("
                                + String.join(", ", monedas) + ").");
            }

            // AP-CU35-04: la liquidacion de esa moneda ya cerrada devuelve lo que hay. No es un error: el
            // planificador reintenta, y volver a cerrar duplicaria la liquidacion. Clave natural (periodo, moneda).
            var existente = liquidaciones.delPeriodo(dsl, periodo.valor(), consolidado.moneda());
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
                                agregadoDelDescuadre(periodo.valor(), consolidado.moneda()),
                                conMoneda(
                                        Map.of(
                                                "periodo", periodo.valor(),
                                                "cobrado", consolidado.cobrado().toPlainString(),
                                                "mayor",
                                                        entrada.saldoDeLaCuentaDeIngresos()
                                                                .toPlainString()),
                                        consolidado.moneda()),
                                UUID.fromString(ctx.traza().id())));
                throw new NoCuadraContraElMayor(consolidado.cobrado(), entrada.saldoDeLaCuentaDeIngresos());
            }

            // R7-33: dos cierres concurrentes del mismo (mes, moneda) leen los dos «no existe» arriba. La base decide
            // quien entra (uq_liquidacion_ingresos_moneda_periodo / ex_liquidacion_ingresos_mes_vacio) y el segundo no
            // inserta nada: recibe la liquidacion del primero, como un reintento (AP-CU35-04), sin otro evento y sin un
            // 409 que el contrato no declara.
            var cerrada = liquidaciones.cerrar(
                    dsl,
                    periodo.valor(),
                    periodo.primerDia(),
                    periodo.ultimoDia(),
                    consolidado,
                    "CERRADA",
                    ctx.usuarioId(),
                    ahora);
            if (cerrada.isEmpty()) {
                var ganadora = liquidaciones
                        .delPeriodo(dsl, periodo.valor(), consolidado.moneda())
                        .orElseThrow(() -> new IllegalStateException("La base rechazo el cierre de " + periodo.valor()
                                + " y no hay liquidacion que lo explique."));
                return new SalidaLiquidacion(
                        ganadora.id(),
                        periodo.valor(),
                        ganadora.totalCobrado(),
                        ganadora.ingresoNeto(),
                        ganadora.moneda(),
                        true,
                        true,
                        null);
            }
            UUID liquidacionId = cerrada.get();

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
    /**
     * R7-34: el agregado del evento de descuadre. Desde P-27 hay una liquidacion por (mes, moneda): BOB y USD del
     * mismo mes son agregados distintos. Sin moneda (mes vacio o pedido viejo) se conserva el del periodo solo.
     */
    public static UUID agregadoDelDescuadre(String periodo, String moneda) {
        String clave = moneda == null ? periodo : periodo + "|" + moneda;
        return UUID.nameUUIDFromBytes(clave.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static Map<String, Object> conMoneda(Map<String, Object> carga, String moneda) {
        if (moneda == null) {
            return carga;
        }
        var conMoneda = new java.util.LinkedHashMap<String, Object>(carga);
        conMoneda.put("moneda", moneda);
        return conMoneda;
    }

    private static boolean esMonedaDelCatalogo(String moneda) {
        for (var conocida : bo.aportaya.plataforma.dominio.Moneda.values()) {
            if (conocida.name().equals(moneda)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code moneda} es la del saldo del mayor y, desde P-27 (contrato 1.2.0), la de la liquidacion que se cierra:
     * opcional en un mes de una sola moneda, necesaria en uno de varias.
     */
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

    /** {@code moneda}: la de esta liquidacion; null si el mes no tuvo movimientos o la liquidacion es anterior a la columna. */
    public record SalidaLiquidacion(
            UUID liquidacionId,
            String periodo,
            BigDecimal totalCobrado,
            BigDecimal ingresoNeto,
            String moneda,
            boolean cuadraContraMayor,
            boolean yaExistia,
            LiquidacionRepositorio.Consolidado consolidado) {}

    /** AP-CU35-03. */
    static final class NoCuadraContraElMayor extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        NoCuadraContraElMayor(BigDecimal cobrado, BigDecimal mayor) {
            super(
                    CodigoError.de(35, 3),
                    "La liquidacion no cuadra contra el mayor: cobrado " + cobrado + " contra " + mayor + ".");
        }
    }
}
