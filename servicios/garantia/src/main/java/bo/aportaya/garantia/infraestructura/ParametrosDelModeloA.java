package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.RegistroDeParametros;
import java.math.BigDecimal;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Los parametros financieros del modelo A (ADR-056 §6, F3.L2.M14), leidos del REGISTRO CENTRAL ({@code tarifas},
 * F3.S8.M2) en cada uso: ninguno vive en el codigo ni en un {@code .yml}, asi un cambio aprobado rige sin redeploy.
 *
 * <p>Solo existe con el modelo A encendido ({@code aportaya.modelo-a.habilitado=true}, apagado por omision). Un
 * parametro sin cargar o un registro caido hace fallar la operacion que lo usa con
 * {@link RegistroDeParametros.ParametroSinCargar}, que nombra el codigo que falta (falla cerrado, sin valor por
 * defecto). Los VALORES los fijan Pablo y Cumplimiento (F3.S8.M3). Las pruebas usan un registro SINTETICO.
 *
 * <p>Las unidades las fija el catalogo: {@code TOPE_DEL_RECARGO} es un porcentaje del aporte en mora
 * ({@code PORCENTAJE_DE_LA_CUOTA}), {@code UMBRAL_DE_SOLVENCIA_DEL_FONDO} un porcentaje del pozo comprometido
 * ({@code PORCENTAJE}) y {@code UMBRAL_DE_DISOLUCION_POR_MORA} un conteo de cuotas impagas.
 */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ParametrosDelModeloA {

    static final String APORTE_FONDO = "APORTE_FONDO_GRUPO";
    static final String DIAS_DE_GRACIA = "DIAS_DE_GRACIA";
    static final String TASA_DE_RECARGO = "TASA_DE_RECARGO";
    static final String TOPE_DEL_RECARGO = "TOPE_DEL_RECARGO";
    static final String UMBRAL_DE_SOLVENCIA = "UMBRAL_DE_SOLVENCIA_DEL_FONDO";
    static final String UMBRAL_DE_DISOLUCION = "UMBRAL_DE_DISOLUCION_POR_MORA";

    /** Un valor con su unidad declarada; la moneda ISO 4217 solo si la unidad es un monto (regla 91.1.2). */
    public record Medida(BigDecimal valor, String unidad, String moneda) {}

    private final RegistroDeParametros registro;

    public ParametrosDelModeloA(RegistroDeParametros registro) {
        this.registro = registro;
    }

    private RegistroDeParametros.Vigente unico(String codigo) {
        var vigentes = registro.vigentes(codigo);
        if (vigentes.isEmpty()) {
            throw new RegistroDeParametros.ParametroSinCargar(codigo, "sin version vigente");
        }
        return vigentes.get(0);
    }

    /** Puntos porcentuales por nivel de puntualidad, uno por cada nivel con version vigente. */
    public Map<String, BigDecimal> porcentajeDelFondoPorNivel() {
        Map<String, BigDecimal> niveles = new TreeMap<>();
        for (var v : registro.vigentes(APORTE_FONDO)) {
            if (v.nivel() != null) {
                niveles.put(v.nivel(), v.valor());
            }
        }
        if (niveles.isEmpty()) {
            throw new RegistroDeParametros.ParametroSinCargar(APORTE_FONDO, "ningun nivel con version vigente");
        }
        return Map.copyOf(niveles);
    }

    public int diasDeGracia() {
        var valor = unico(DIAS_DE_GRACIA).valor();
        try {
            return valor.intValueExact();
        } catch (ArithmeticException conDecimales) {
            throw new RegistroDeParametros.ParametroSinCargar(DIAS_DE_GRACIA, "no son dias enteros: " + valor);
        }
    }

    public BigDecimal tasaDeRecargo() {
        return unico(TASA_DE_RECARGO).valor();
    }

    public Medida topeDelRecargo() {
        return new Medida(unico(TOPE_DEL_RECARGO).valor(), "PORCENTAJE_DE_LA_CUOTA", null);
    }

    public Medida umbralDeSolvencia() {
        var v = unico(UMBRAL_DE_SOLVENCIA);
        // La unidad la fija el catalogo y viaja implicita: con moneda es un MONTO, sin ella un PORCENTAJE (el registro
        // rechaza una moneda en un parametro que no es MONTO, PropuestaDeParametro).
        return new Medida(v.valor(), v.moneda() == null ? "PORCENTAJE" : "MONTO", v.moneda());
    }

    public Medida umbralDeDisolucionAutomatica() {
        return new Medida(unico(UMBRAL_DE_DISOLUCION).valor(), "CUOTAS_IMPAGAS", null);
    }
}
