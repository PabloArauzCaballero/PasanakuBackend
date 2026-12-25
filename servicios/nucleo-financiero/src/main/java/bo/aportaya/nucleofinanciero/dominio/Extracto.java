package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-15 · El extracto de un periodo: saldo inicial, cada movimiento con el saldo que deja, totales y saldo final. Puro.
 *
 * <p>El saldo es el total de la cuenta, disponible mas retenido: retener no es un movimiento, y descontarlo dejaria un
 * extracto que no se puede seguir renglon por renglon.
 */
public record Extracto(
        LocalDate desde,
        LocalDate hasta,
        Moneda moneda,
        Dinero saldoInicial,
        List<Linea> lineas,
        Dinero totalDebitos,
        Dinero totalCreditos,
        Dinero saldoFinal) {

    /** Mas de un año no entra en un documento que alguien vaya a leer. */
    public static final int MAXIMO_DE_DIAS = 366;

    /** Un movimiento como esta en el libro. */
    public record Asentado(
            UUID transaccionId,
            String tipo,
            boolean credito,
            Dinero monto,
            String glosa,
            boolean simulado,
            OffsetDateTime cuando) {}

    /** El mismo movimiento como lo lee su dueño; {@code debito} o {@code credito}, nunca los dos. */
    public record Linea(
            LocalDateTime cuando,
            String descripcion,
            String referencia,
            Optional<Dinero> debito,
            Optional<Dinero> credito,
            Dinero saldo,
            boolean simulado) {}

    /** @param asentados los del periodo, del mas viejo al mas nuevo */
    public static Extracto componer(
            LocalDate desde, LocalDate hasta, Dinero saldoInicial, List<Asentado> asentados) {
        Dinero saldo = saldoInicial;
        Dinero debitos = Dinero.cero(saldoInicial.moneda());
        Dinero creditos = debitos;
        var lineas = new ArrayList<Linea>(asentados.size());
        for (Asentado a : asentados) {
            if (a.credito()) {
                saldo = saldo.mas(a.monto());
                creditos = creditos.mas(a.monto());
            } else {
                saldo = saldo.menos(a.monto());
                debitos = debitos.mas(a.monto());
            }
            lineas.add(new Linea(
                    a.cuando().atZoneSameInstant(Reloj.ZONA).toLocalDateTime(),
                    DescripcionDeMovimiento.de(a.tipo(), a.credito(), a.glosa()),
                    referencia(a.transaccionId()),
                    a.credito() ? Optional.empty() : Optional.of(a.monto()),
                    a.credito() ? Optional.of(a.monto()) : Optional.empty(),
                    saldo,
                    a.simulado()));
        }
        return new Extracto(
                desde, hasta, saldoInicial.moneda(), saldoInicial, List.copyOf(lineas), debitos, creditos, saldo);
    }

    public boolean incluyeSimulados() {
        return lineas.stream().anyMatch(Linea::simulado);
    }

    /** Lo que se le dice a soporte para ubicar la transaccion: el comienzo de su identificador. */
    private static String referencia(UUID transaccionId) {
        return transaccionId.toString().substring(0, 13).toUpperCase(java.util.Locale.ROOT);
    }
}
