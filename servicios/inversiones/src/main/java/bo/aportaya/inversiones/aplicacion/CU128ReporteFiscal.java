package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.OrigenDatos;
import bo.aportaya.inversiones.infraestructura.CatalogoRepositorio;
import bo.aportaya.inversiones.infraestructura.ComprobanteRepositorio;
import bo.aportaya.inversiones.infraestructura.ComprobanteRepositorio.Comprobante;
import bo.aportaya.inversiones.infraestructura.DistribucionRepositorio;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio;
import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio.Instruccion;
import bo.aportaya.inversiones.infraestructura.PosicionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * CU-128 · Reporte de comprobantes del titular en un periodo, con principal, interes,
 * impuesto y comision SEPARADOS, reconciliado contra lo que paso de verdad en el libro.
 *
 * <p>Cada comprobante es una linea. Se cruza con la instruccion que movio la plata en el libro
 * (el debito de la suscripcion o el credito de la liquidacion) y la linea queda
 * {@code CONCILIADA} solo si la instruccion esta aplicada y su monto es el principal (suscripcion)
 * o el neto (liquidacion). Una linea cuyo credito todavia no llego al libro se muestra
 * {@code PENDIENTE_EN_LIBRO}, no se esconde, y una que no cuadra es {@code DIFERENCIA}.
 *
 * <p>El reporte NO es una declaracion tributaria: el tratamiento fiscal de los intereses y de
 * la comision lo define fiscal ({@code DR-INV-03}); mientras tanto la retencion es una tasa
 * SINTETICA de las condiciones de cada producto y el reporte lo dice en su propio encabezado.
 */
@Service
public class CU128ReporteFiscal {

    public static final String CONCILIADA = "CONCILIADA";
    public static final String PENDIENTE_EN_LIBRO = "PENDIENTE_EN_LIBRO";
    public static final String DIFERENCIA = "DIFERENCIA";
    public static final String SIN_INSTRUCCION = "SIN_INSTRUCCION";
    static final int PERIODO_MAXIMO_DIAS = 366;

    public static final String NOTA_FISCAL = "Reporte de movimientos, no una declaracion tributaria. La retencion es"
            + " una tasa SINTETICA de las condiciones de cada producto: el tratamiento fiscal real (DR-INV-03) esta"
            + " pendiente de la definicion de fiscal.";

    public record Linea(
            UUID comprobanteId,
            UUID posicionId,
            String productoCodigo,
            String tipo,
            LocalDate fecha,
            BigDecimal principal,
            BigDecimal interes,
            BigDecimal impuesto,
            BigDecimal comision,
            BigDecimal perdidaRealizada,
            BigDecimal neto,
            String moneda,
            OrigenDatos origen,
            String estadoEnLibro) {}

    public record Totales(
            BigDecimal principalSuscrito,
            BigDecimal principalDevuelto,
            BigDecimal interes,
            BigDecimal impuesto,
            BigDecimal comision,
            BigDecimal perdidaRealizada,
            BigDecimal netoAcreditado) {}

    /**
     * Los totales y los montos de conciliacion de UNA moneda (regla 91.1.2): cada comprobante suma solo en el renglon
     * de su {@code moneda}. Orden por moneda, para que el reporte y el CSV sean deterministas.
     */
    public record TotalesPorMoneda(
            String moneda,
            Totales totales,
            BigDecimal debitadoSegunComprobantes,
            BigDecimal debitadoEnLibro,
            BigDecimal acreditadoSegunComprobantes,
            BigDecimal acreditadoEnLibro) {}

    /** Los cuatro montos son null si el periodo tiene comprobantes en mas de una moneda: ver {@link TotalesPorMoneda}. */
    public record Conciliacion(
            BigDecimal debitadoSegunComprobantes,
            BigDecimal debitadoEnLibro,
            BigDecimal acreditadoSegunComprobantes,
            BigDecimal acreditadoEnLibro,
            int lineasPendientesEnLibro,
            int lineasConDiferencia,
            int distribucionesConDiscrepancia,
            boolean cuadra) {}

    public record Reporte(
            LocalDate desde,
            LocalDate hasta,
            List<Linea> lineas,
            // null si hay comprobantes en mas de una moneda (contrato 1.2.0): ver totalesPorMoneda.
            Totales totales,
            List<TotalesPorMoneda> totalesPorMoneda,
            Conciliacion conciliacion,
            OrigenDatos origen,
            boolean aptoProduccion,
            String notaFiscal) {}

    private final Datos datos;
    private final Transaccionar tx;
    private final ComprobanteRepositorio comprobantes;
    private final InstruccionRepositorio instrucciones;
    private final DistribucionRepositorio distribuciones;
    private final PosicionRepositorio posiciones;
    private final CatalogoRepositorio catalogo;

    public CU128ReporteFiscal(
            Datos datos,
            Transaccionar tx,
            ComprobanteRepositorio comprobantes,
            InstruccionRepositorio instrucciones,
            DistribucionRepositorio distribuciones,
            PosicionRepositorio posiciones,
            CatalogoRepositorio catalogo) {
        this.datos = datos;
        this.tx = tx;
        this.comprobantes = comprobantes;
        this.instrucciones = instrucciones;
        this.distribuciones = distribuciones;
        this.posiciones = posiciones;
        this.catalogo = catalogo;
    }

    public Reporte reporte(LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        validar(desde, hasta);
        OffsetDateTime inicio = desde.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        return tx.en(() -> datos.conContexto(ctx, dsl -> {
            List<Comprobante> lista = comprobantes.delTitular(dsl, ctx.usuarioId(), inicio, fin);
            Map<UUID, EnElLibro> delLibro =
                    instrucciones
                            .deOrigenes(
                                    dsl,
                                    lista.stream().map(Comprobante::origenId).toList())
                            .stream()
                            .filter(i ->
                                    Set.of("DEBITAR", "ACREDITAR", "RENDIR").contains(i.tipo()))
                            .collect(Collectors.toMap(Instruccion::origenId, EnElLibro::de, EnElLibro::junto));
            Map<UUID, String> codigos = new HashMap<>();
            List<Linea> lineas = lista.stream()
                    .map(c -> linea(c, delLibro.get(c.origenId()), codigoDe(dsl, c.posicionId(), codigos)))
                    .toList();
            int discrepancias = (int) distribuciones.delTitular(dsl, ctx.usuarioId(), inicio, fin).stream()
                    .filter(d -> "DISCREPANCIA".equals(d.estado()))
                    .count();
            return armar(desde, hasta, lineas, lista, delLibro, discrepancias);
        }));
    }

    /** El mismo reporte como CSV (separador coma, decimales con punto), con el encabezado fiscal y una fila de totales. */
    public String exportarCsv(LocalDate desde, LocalDate hasta, ContextoSesion ctx) {
        return ExportacionFiscal.csv(reporte(desde, hasta, ctx));
    }

    private String codigoDe(org.jooq.DSLContext dsl, UUID posicionId, Map<UUID, String> cache) {
        return cache.computeIfAbsent(posicionId, id -> posiciones
                .porId(dsl, id)
                .flatMap(p -> catalogo.porId(dsl, p.productoId()))
                .map(CatalogoRepositorio.Producto::codigo)
                .orElse("?"));
    }

    /**
     * Lo que el libro hizo por UN comprobante. Un rescate con ganancia tiene dos instrucciones (capital y rendimiento): se
     * informa como aplicado solo lo aplicado, y la linea sigue pendiente mientras falte una.
     */
    private record EnElLibro(String estado, BigDecimal aplicado) {

        static EnElLibro de(Instruccion i) {
            return new EnElLibro(i.estado(), "APLICADA".equals(i.estado()) ? i.monto() : BigDecimal.ZERO.setScale(2));
        }

        EnElLibro junto(EnElLibro otra) {
            return new EnElLibro("APLICADA".equals(estado) ? otra.estado : estado, aplicado.add(otra.aplicado));
        }
    }

    private static Linea linea(Comprobante c, EnElLibro i, String codigo) {
        var d = c.d();
        BigDecimal esperado = "SUSCRIPCION".equals(c.tipo()) ? d.principal() : d.neto();
        String estado;
        if (i == null) {
            estado = SIN_INSTRUCCION;
        } else if ("PENDIENTE".equals(i.estado())) {
            estado = PENDIENTE_EN_LIBRO;
        } else if ("APLICADA".equals(i.estado()) && i.aplicado().compareTo(esperado) == 0) {
            estado = CONCILIADA;
        } else {
            estado = DIFERENCIA;
        }
        return new Linea(
                c.id(),
                c.posicionId(),
                codigo,
                c.tipo(),
                c.emitidoEn().atZoneSameInstant(Reloj.ZONA).toLocalDate(),
                d.principal(),
                d.interes(),
                d.impuesto(),
                d.comision(),
                d.perdidaRealizada(),
                d.neto(),
                c.moneda(),
                OrigenDatos.valueOf(c.origen()),
                estado);
    }

    private static Reporte armar(
            LocalDate desde,
            LocalDate hasta,
            List<Linea> lineas,
            List<Comprobante> lista,
            Map<UUID, EnElLibro> delLibro,
            int discrepancias) {
        Map<String, List<Comprobante>> porMoneda =
                new TreeMap<>(lista.stream().collect(Collectors.groupingBy(Comprobante::moneda)));
        List<TotalesPorMoneda> totales = porMoneda.entrySet().stream()
                .map(e -> sumar(e.getKey(), e.getValue(), delLibro))
                .toList();
        // Un periodo sin comprobantes no tiene moneda de la que hablar; se informa en cero como antes (la capa web lo
        // etiqueta BOB, que es la unica moneda en que hoy se constituyen posiciones).
        TotalesPorMoneda unico =
                totales.size() == 1 ? totales.get(0) : totales.isEmpty() ? sumar(null, List.of(), delLibro) : null;
        int pendientes = (int) lineas.stream()
                .filter(l -> PENDIENTE_EN_LIBRO.equals(l.estadoEnLibro()))
                .count();
        int diferencias = (int) lineas.stream()
                .filter(l -> DIFERENCIA.equals(l.estadoEnLibro()) || SIN_INSTRUCCION.equals(l.estadoEnLibro()))
                .count();
        boolean cuadra = pendientes == 0 && diferencias == 0 && discrepancias == 0;
        boolean sintetico = lineas.stream().anyMatch(l -> l.origen() == OrigenDatos.SINTETICO);
        return new Reporte(
                desde,
                hasta,
                lineas,
                unico == null ? null : unico.totales(),
                totales,
                new Conciliacion(
                        unico == null ? null : unico.debitadoSegunComprobantes(),
                        unico == null ? null : unico.debitadoEnLibro(),
                        unico == null ? null : unico.acreditadoSegunComprobantes(),
                        unico == null ? null : unico.acreditadoEnLibro(),
                        pendientes,
                        diferencias,
                        discrepancias,
                        cuadra),
                sintetico || lineas.isEmpty() ? OrigenDatos.SINTETICO : OrigenDatos.VERIFICADO,
                false,
                NOTA_FISCAL);
    }

    /** Los totales de comprobantes de UNA sola moneda: quien llama ya los agrupo. */
    private static TotalesPorMoneda sumar(String moneda, List<Comprobante> deUnaMoneda, Map<UUID, EnElLibro> delLibro) {
        BigDecimal cero = BigDecimal.ZERO.setScale(2);
        BigDecimal suscrito = cero;
        BigDecimal devuelto = cero;
        BigDecimal interes = cero;
        BigDecimal impuesto = cero;
        BigDecimal comision = cero;
        BigDecimal perdida = cero;
        BigDecimal acreditado = cero;
        BigDecimal debitadoEnLibro = cero;
        BigDecimal acreditadoEnLibro = cero;
        for (Comprobante c : deUnaMoneda) {
            var d = c.d();
            EnElLibro i = delLibro.get(c.origenId());
            BigDecimal aplicado = i == null ? cero : i.aplicado();
            if ("SUSCRIPCION".equals(c.tipo())) {
                suscrito = suscrito.add(d.principal());
                debitadoEnLibro = debitadoEnLibro.add(aplicado);
            } else {
                devuelto = devuelto.add(d.principal());
                interes = interes.add(d.interes());
                impuesto = impuesto.add(d.impuesto());
                comision = comision.add(d.comision());
                perdida = perdida.add(d.perdidaRealizada());
                acreditado = acreditado.add(d.neto());
                acreditadoEnLibro = acreditadoEnLibro.add(aplicado);
            }
        }
        return new TotalesPorMoneda(
                moneda,
                new Totales(suscrito, devuelto, interes, impuesto, comision, perdida, acreditado),
                suscrito,
                debitadoEnLibro,
                acreditado,
                acreditadoEnLibro);
    }

    private static void validar(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw Errores.de(128, 1, "El periodo es invalido: la fecha final no puede ser anterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= PERIODO_MAXIMO_DIAS) {
            throw Errores.de(128, 1, "El periodo no puede pasar de " + PERIODO_MAXIMO_DIAS + " dias.");
        }
    }
}
