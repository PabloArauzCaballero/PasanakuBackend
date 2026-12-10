package bo.aportaya.garantia;

import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import java.util.Map;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/** Parametros del modelo A SINTETICOS para pruebas: no son una propuesta ni tienen procedencia (D32). */
public final class ParametrosSinteticos {

    private ParametrosSinteticos() {}

    public static ParametrosDelModeloA parametros() {
        return parametros(Map.of());
    }

    /** Los sinteticos con alguna clave pisada (por ejemplo el umbral de solvencia). */
    public static ParametrosDelModeloA parametros(Map<String, String> pisados) {
        var p = "aportaya.modelo-a.parametros.";
        var base = new java.util.HashMap<String, Object>(Map.ofEntries(
                Map.entry(p + "porcentaje-del-fondo-por-nivel.NIVEL-INICIAL", "2.00"),
                Map.entry(p + "porcentaje-del-fondo-por-nivel.NIVEL-ALTO", "1.50"),
                Map.entry(p + "dias-de-gracia", "3"),
                Map.entry(p + "tasa-de-recargo", "1.25"),
                Map.entry(p + "tope-del-recargo.valor", "10.00"),
                Map.entry(p + "tope-del-recargo.unidad", "PORCENTAJE_DE_LA_CUOTA"),
                Map.entry(p + "umbral-de-solvencia.valor", "500.00"),
                Map.entry(p + "umbral-de-solvencia.unidad", "MONTO"),
                Map.entry(p + "umbral-de-solvencia.moneda", "BOB"),
                Map.entry(p + "umbral-de-disolucion-automatica.valor", "3"),
                Map.entry(p + "umbral-de-disolucion-automatica.unidad", "CUOTAS_IMPAGAS")));
        pisados.forEach((k, v) -> base.put(p + k, v));
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("sintetico", base));
        return new ParametrosDelModeloA(env);
    }
}
