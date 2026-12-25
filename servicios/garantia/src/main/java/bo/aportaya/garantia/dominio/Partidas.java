package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.List;
import java.util.Map;

/** Armado de las partidas que garantia PROPONE al mayor (invariante 12: aqui no se escribe el libro). */
final class Partidas {

    private Partidas() {}

    /** {@code D debe / H haber} por {@code monto}; sin partidas si el monto es cero (nada que asentar). */
    static List<Map<String, Object>> dos(String debe, String haber, Dinero monto) {
        if (monto.esCero()) {
            return List.of();
        }
        String cero = Dinero.cero(monto.moneda()).toString();
        String m = monto.toString();
        String moneda = monto.moneda().name();
        return List.of(
                Map.of("cuenta", debe, "debe", m, "haber", cero, "moneda", moneda),
                Map.of("cuenta", haber, "debe", cero, "haber", m, "moneda", moneda));
    }
}
