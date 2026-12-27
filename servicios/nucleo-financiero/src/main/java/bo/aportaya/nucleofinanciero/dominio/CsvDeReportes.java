package bo.aportaya.nucleofinanciero.dominio;

import static bo.aportaya.nucleofinanciero.dominio.CsvDelLibro.fila;
import static bo.aportaya.nucleofinanciero.dominio.CsvDelLibro.importe;
import static bo.aportaya.nucleofinanciero.dominio.CsvDelLibro.texto;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/** CU-193 · sumas y saldos y mayor de una cuenta, con las mismas reglas de CSV que el libro ({@link CsvDelLibro}). */
public final class CsvDeReportes {

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(PeriodoDeControl.BOLIVIA);

    public record Cuenta(String codigo, String nombre, String moneda, boolean deudora) {}

    /** {@code saldoInicial} ya viene con el signo de la naturaleza de la cuenta. */
    public record Sumas(Cuenta cuenta, BigDecimal saldoInicial, BigDecimal debe, BigDecimal haber) {
        public BigDecimal saldoFinal() {
            return saldoInicial.add(movido(cuenta, debe, haber));
        }
    }

    private CsvDeReportes() {}

    public static byte[] sumasYSaldos(LocalDate desde, LocalDate hasta, List<Sumas> sumas) {
        var filas = new ArrayList<String>();
        filas.add(fila(Stream.of("Sumas y saldos", "Del " + desde, "al " + hasta)));
        filas.add(fila(
                Stream.of("Cuenta", "Nombre de la cuenta", "Moneda", "Saldo inicial", "Debe", "Haber", "Saldo final")));
        // Los totales de debe y haber por moneda tienen que coincidir: es la comprobacion del reporte.
        Map<String, BigDecimal[]> totales = new LinkedHashMap<>();
        for (Sumas s : sumas) {
            filas.add(fila(Stream.of(
                    texto(s.cuenta().codigo()),
                    texto(s.cuenta().nombre()),
                    s.cuenta().moneda(),
                    importe(s.saldoInicial()),
                    importe(s.debe()),
                    importe(s.haber()),
                    importe(s.saldoFinal()))));
            var t = totales.computeIfAbsent(
                    s.cuenta().moneda(), m -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            t[0] = t[0].add(s.debe());
            t[1] = t[1].add(s.haber());
        }
        filas.add("");
        totales.forEach((moneda, t) ->
                filas.add(fila(Stream.of("Total " + moneda, "Debe", importe(t[0]), "Haber", importe(t[1])))));
        return bytes(filas);
    }

    /** @param asientos del mas viejo al mas nuevo */
    public static byte[] mayor(
            Cuenta cuenta,
            LocalDate desde,
            LocalDate hasta,
            BigDecimal saldoInicial,
            List<AsientoDelLibro> asientos,
            Map<UUID, LocalDate> diaContable,
            Map<UUID, List<AsientoDelLibro.Linea>> lineas) {
        var filas = new ArrayList<String>();
        filas.add(fila(Stream.of("Mayor", texto(cuenta.codigo()), texto(cuenta.nombre()), cuenta.moneda())));
        filas.add(fila(Stream.of("Del " + desde, "al " + hasta)));
        filas.add(fila(Stream.of(
                "Asiento", "Fecha contable", "Fecha del hecho (Bolivia)", "Detalle", "Debe", "Haber", "Saldo")));
        filas.add(fila(Stream.of("", "", "", "Saldo inicial", "", "", importe(saldoInicial))));
        BigDecimal saldo = saldoInicial;
        for (AsientoDelLibro a : asientos) {
            for (var l : lineas.getOrDefault(a.id(), List.of())) {
                if (!l.codigo().equals(cuenta.codigo())) {
                    continue;
                }
                saldo = saldo.add(movido(cuenta, l.debe(), l.haber()));
                filas.add(fila(Stream.of(
                        Long.toString(a.numero()),
                        diaContable.get(a.id()).toString(),
                        FECHA.format(a.fecha()),
                        texto(a.glosa()),
                        importe(l.debe()),
                        importe(l.haber()),
                        importe(saldo))));
            }
        }
        filas.add(fila(Stream.of("", "", "", "Saldo final", "", "", importe(saldo))));
        return bytes(filas);
    }

    private static BigDecimal movido(Cuenta cuenta, BigDecimal debe, BigDecimal haber) {
        return cuenta.deudora() ? debe.subtract(haber) : haber.subtract(debe);
    }

    private static byte[] bytes(List<String> filas) {
        return ("\uFEFF" + String.join("\r\n", filas) + "\r\n").getBytes(StandardCharsets.UTF_8);
    }
}
