package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import java.util.Objects;
import org.jooq.DSLContext;

/** Exclusión transaccional del mismo scope que un índice de idempotencia. */
final class BloqueoDeIdempotencia {

    private static final CodigoError CERRADA = CodigoError.de(0, 5);

    private BloqueoDeIdempotencia() {}

    /** Serializa reintentos iguales hasta el commit o rollback. */
    static void tomar(DSLContext dsl, String recurso, String... partes) {
        // Una colisión del hash solo agrega espera: el resultado siempre se relee por scope real.
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))", candado(recurso, partes));
    }

    /**
     * Para una operación que quien la pidió puede cerrar (R-BIL-58). Con el candado tomado: una clave cerrada no se usa, y ese
     * rechazo es definitivo.
     */
    static void tomarAbierta(DSLContext dsl, AlcanceDeClave alcance) {
        tomar(dsl, alcance.recurso(), alcance.partes());
        if (estaCerrada(dsl, alcance)) {
            throw new ConflictoDeEstado(
                    CERRADA, "Ese pedido se cerro sin hacerse. Si todavia lo queres, pedilo de nuevo.");
        }
    }

    /** Falso si la operación está corriendo ahora: no se espera. */
    static boolean intentar(DSLContext dsl, AlcanceDeClave alcance) {
        return Boolean.TRUE.equals(dsl.fetchSingle(
                        "SELECT pg_try_advisory_xact_lock(hashtextextended(?, 0::bigint))",
                        candado(alcance.recurso(), alcance.partes()))
                .get(0, Boolean.class));
    }

    private static boolean estaCerrada(DSLContext dsl, AlcanceDeClave alcance) {
        return dsl.fetchOptional(
                        "SELECT 1 FROM nucleo_financiero.clave_cerrada WHERE recurso = ? AND alcance = ? AND clave_idempotencia = ?",
                        alcance.recurso(),
                        alcance.dueno(),
                        alcance.clave())
                .isPresent();
    }

    private static String candado(String recurso, String... partes) {
        StringBuilder alcance = new StringBuilder(Objects.requireNonNull(recurso, "recurso"));
        for (String parte : partes) {
            String noNula = Objects.requireNonNull(parte, "parte del scope");
            alcance.append('|').append(noNula.length()).append(':').append(noNula);
        }
        return alcance.toString();
    }
}
