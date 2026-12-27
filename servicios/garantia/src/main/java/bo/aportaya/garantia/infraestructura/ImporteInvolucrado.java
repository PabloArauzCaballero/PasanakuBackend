package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import org.jooq.Record;

/** Lo que se le imputa a la persona, con su moneda (regla 91.1.2). */
final class ImporteInvolucrado {

    private ImporteInvolucrado() {}

    /** Los expedientes de antes no guardaban la moneda: se leen en bolivianos, como hasta ahora. */
    static Dinero de(Record f) {
        String moneda = f.get("moneda", String.class);
        return Dinero.de(
                f.get("monto_involucrado", BigDecimal.class),
                moneda == null ? Moneda.BOB : Moneda.valueOf(moneda.trim()));
    }
}
