package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/** CU-24 · la cabecera de un asiento del mayor tal como la lee un operador. */
public record AsientoDelLibro(
        UUID id,
        long numero,
        OffsetDateTime fecha,
        String glosa,
        String origenTipo,
        UUID origenId,
        Optional<UUID> grupoId,
        String estado,
        Optional<UUID> reversaDe,
        Optional<UUID> reversadoPor,
        Optional<Operacion> operacion) {

    /** {@code estado = REVERSADO} marca al contra-asiento (R-AUD-11): lo que lee contabilidad sale de los enlaces. */
    public enum Situacion {
        VIGENTE,
        REVERSADO,
        REVERSA
    }

    public Situacion situacion() {
        if (reversaDe.isPresent()) {
            return Situacion.REVERSA;
        }
        return reversadoPor.isPresent() ? Situacion.REVERSADO : Situacion.VIGENTE;
    }

    /** {@code auxiliarId}: la billetera de la que es la linea. Falta en los asientos que no la guardan. */
    public record Linea(
            String codigo, String nombre, BigDecimal debe, BigDecimal haber, String moneda, Optional<UUID> auxiliarId) {
        public Linea(String codigo, String nombre, BigDecimal debe, BigDecimal haber, String moneda) {
            this(codigo, nombre, debe, haber, moneda, Optional.empty());
        }
    }

    /** La operacion que lo origino. {@code transaccionId} y {@code tipo} faltan si no movio una billetera (entrega). */
    public record Operacion(ClaseDeOperacion clase, UUID id, Optional<UUID> transaccionId, Optional<String> tipo) {}

    /** El debe y el haber de una moneda. Nunca se suman dos (regla 91.1.2). */
    public record Total(String moneda, BigDecimal debe, BigDecimal haber) {

        private Total mas(Linea l) {
            return new Total(moneda, debe.add(l.debe()), haber.add(l.haber()));
        }
    }

    public static List<Total> totales(Collection<Linea> lineas) {
        var porMoneda = new TreeMap<String, Total>();
        for (Linea l : lineas) {
            porMoneda.merge(l.moneda(), new Total(l.moneda(), l.debe(), l.haber()), (t, nuevo) -> t.mas(l));
        }
        return List.copyOf(porMoneda.values());
    }

    /** Lo mismo que exige la base (R-AUD-05, R-AUD-12): dos lineas o mas, una sola moneda, debe igual a haber. */
    public static boolean cuadra(Collection<Linea> lineas) {
        var totales = totales(lineas);
        return lineas.size() > 1
                && totales.size() == 1
                && totales.get(0).debe().compareTo(totales.get(0).haber()) == 0;
    }
}
