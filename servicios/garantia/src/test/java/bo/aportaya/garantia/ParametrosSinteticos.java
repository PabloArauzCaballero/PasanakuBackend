package bo.aportaya.garantia;

import bo.aportaya.garantia.dominio.puertos.RegistroDeParametros;
import bo.aportaya.garantia.infraestructura.ParametrosDelModeloA;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parametros del modelo A SINTETICOS para pruebas: un DOBLE declarado del registro central (regla 65), no el
 * registro real. No son una propuesta ni tienen procedencia (D32).
 */
public final class ParametrosSinteticos {

    private ParametrosSinteticos() {}

    /** El doble del registro: responde lo que se le carga y, para un codigo sin cargar, falla cerrado como el real. */
    public static final class Registro implements RegistroDeParametros {
        private final Map<String, List<Vigente>> cargados = new HashMap<>();

        public Registro con(String codigo, String nivel, String valor, String moneda) {
            cargados.merge(
                    codigo,
                    List.of(new Vigente(nivel, new BigDecimal(valor), moneda)),
                    (a, b) -> java.util.stream.Stream.concat(a.stream(), b.stream())
                            .toList());
            return this;
        }

        public Registro sin(String codigo) {
            cargados.remove(codigo);
            return this;
        }

        public Registro reemplazar(String codigo, String nivel, String valor, String moneda) {
            cargados.remove(codigo);
            return con(codigo, nivel, valor, moneda);
        }

        @Override
        public List<Vigente> vigentes(String codigo) {
            var v = cargados.get(codigo);
            if (v == null) {
                throw new ParametroSinCargar(codigo, "doble sin ese parametro cargado");
            }
            return v;
        }
    }

    /** El registro sintetico completo. */
    public static Registro registro() {
        return new Registro()
                .con("APORTE_FONDO_GRUPO", "NIVEL-INICIAL", "2.00", null)
                .con("APORTE_FONDO_GRUPO", "NIVEL-ALTO", "1.50", null)
                .con("DIAS_DE_GRACIA", null, "3", null)
                .con("TASA_DE_RECARGO", null, "1.25", null)
                .con("TOPE_DEL_RECARGO", null, "10.00", null)
                .con("UMBRAL_DE_SOLVENCIA_DEL_FONDO", null, "500.00", "BOB")
                .con("UMBRAL_DE_DISOLUCION_POR_MORA", null, "3", null);
    }

    public static ParametrosDelModeloA parametros() {
        return new ParametrosDelModeloA(registro());
    }

    public static ParametrosDelModeloA parametros(RegistroDeParametros registro) {
        return new ParametrosDelModeloA(registro);
    }
}
