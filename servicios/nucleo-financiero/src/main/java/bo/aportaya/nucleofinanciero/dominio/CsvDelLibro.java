package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Linea;
import bo.aportaya.nucleofinanciero.dominio.AsientoDelLibro.Total;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * CU-193 · el libro como archivo de planilla: una fila por linea y, al final, la cantidad de asientos y los totales por moneda.
 *
 * <p>RFC 4180 con marca de orden de bytes (Excel lee los acentos) y los textos neutralizados contra formulas (OWASP CSV
 * Injection): la glosa puede traer texto que alguien escribio.
 */
public final class CsvDelLibro {

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(PeriodoDeControl.BOLIVIA);
    /** Los cuatro ultimos son los signos = + - @ de ancho completo. */
    private static final Pattern FORMULA =
            Pattern.compile("[\\s\\p{Z}\\p{Cf}]*[=+\\-@\uFF1D\uFF0B\uFF0D\uFF20]|[\\t\\r\\n]");

    /** Quien abre el archivo elige el separador: con «;», «pago;=1+1» se parte y la segunda parte quedaria como formula. */
    private static final Pattern FORMULA_ADENTRO =
            Pattern.compile("([;,|\\t\\r\\n])([\\s\\p{Z}\\p{Cf}\"]*)([=+\\-@\uFF1D\uFF0B\uFF0D\uFF20])");

    private static final List<String> ENCABEZADO = List.of(
            "Asiento",
            "Fecha (Bolivia)",
            "Detalle",
            "Situación",
            "Corrige al asiento",
            "Corregido por el asiento",
            "Origen",
            "Movimiento",
            "Identificador de la operación",
            "Cuenta",
            "Nombre de la cuenta",
            "Debe",
            "Haber",
            "Moneda",
            "Cuadra",
            "Billetera");

    private CsvDelLibro() {}

    /** @param numeros el numero de cada asiento nombrado en una reversa, aunque haya quedado fuera del filtro */
    public static byte[] escribir(
            List<AsientoDelLibro> asientos, Map<UUID, List<Linea>> lineas, Map<UUID, Long> numeros) {
        var filas = new ArrayList<String>();
        filas.add(fila(ENCABEZADO.stream()));
        for (AsientoDelLibro a : asientos) {
            var suyas = lineas.getOrDefault(a.id(), List.of());
            boolean cuadra = AsientoDelLibro.cuadra(suyas);
            if (suyas.isEmpty()) {
                // Un asiento sin lineas tambien se exporta: esconderlo seria esconder el problema.
                filas.add(fila(Stream.concat(cabecera(a, numeros), Stream.of("", "", "", "", "", "No", ""))));
            }
            for (Linea l : suyas) {
                filas.add(fila(Stream.concat(
                        cabecera(a, numeros),
                        Stream.of(
                                texto(l.codigo()),
                                texto(l.nombre()),
                                importe(l.debe()),
                                importe(l.haber()),
                                l.moneda(),
                                cuadra ? "Sí" : "No",
                                l.auxiliarId().map(UUID::toString).orElse("")))));
            }
        }
        filas.add("");
        filas.add(fila(Stream.of("Cantidad de asientos", Integer.toString(asientos.size()))));
        for (Total t : AsientoDelLibro.totales(asientos.stream()
                .flatMap(a -> lineas.getOrDefault(a.id(), List.of()).stream())
                .toList())) {
            filas.add(fila(Stream.of("Total " + t.moneda(), "Debe", importe(t.debe()), "Haber", importe(t.haber()))));
        }
        return ("\uFEFF" + String.join("\r\n", filas) + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    private static Stream<String> cabecera(AsientoDelLibro a, Map<UUID, Long> numeros) {
        return Stream.of(
                Long.toString(a.numero()),
                FECHA.format(a.fecha()),
                texto(a.glosa()),
                a.situacion().name(),
                a.reversaDe().map(numeros::get).map(String::valueOf).orElse(""),
                a.reversadoPor().map(numeros::get).map(String::valueOf).orElse(""),
                a.origenTipo(),
                a.operacion().flatMap(AsientoDelLibro.Operacion::tipo).orElse(""),
                a.operacion().map(o -> o.id().toString()).orElse(a.origenId().toString()));
    }

    static String fila(Stream<String> celdas) {
        return celdas.map(CsvDelLibro::celda).collect(Collectors.joining(","));
    }

    private static String celda(String valor) {
        return valor.chars().anyMatch(c -> ",;\"\r\n".indexOf(c) >= 0)
                ? "\"" + valor.replace("\"", "\"\"") + "\""
                : valor;
    }

    /**
     * Un texto que empieza como formula se antepone con comilla simple para que la planilla no lo ejecute. Cuenta el primer
     * caracter visible: hay planillas que ignoran los espacios de adelante y leen los signos de ancho completo como los comunes.
     */
    static String texto(String valor) {
        String seguro = FORMULA_ADENTRO.matcher(valor).replaceAll("$1$2'$3");
        return FORMULA.matcher(valor).lookingAt() ? "'" + seguro : seguro;
    }

    static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}
