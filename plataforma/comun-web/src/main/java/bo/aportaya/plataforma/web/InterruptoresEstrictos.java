package bo.aportaya.plataforma.web;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.apache.commons.logging.Log;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.logging.DeferredLogFactory;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;

/**
 * Un interruptor vale exactamente {@code true} o {@code false}; con cualquier otra cosa el servicio NO arranca.
 *
 * <p>Hace falta porque Spring no lee igual segun quien pregunta (medido en 3.5): con «true » o «1», {@code @Value} entiende
 * encendido y {@code @ConditionalOnProperty} apagado; con «si» o vacio, este ultimo apaga en silencio. Una proteccion o un
 * registro contable quedaban apagados mientras el tablero los daba por encendidos.
 *
 * <p>No hay lista que mantener: es interruptor toda propiedad de {@code aportaya.*}, {@code cumplimiento.*} o
 * {@code management.*} cuyo valor declarado es {@code true}, {@code false} o <code>${VARIABLE:true|false}</code>. Al arrancar
 * deja en el log el valor EFECTIVO de cada una.
 */
public class InterruptoresEstrictos implements EnvironmentPostProcessor {

    private static final Pattern NUESTRAS = Pattern.compile("(aportaya|cumplimiento|management)\\..+");
    private static final Pattern DECLARADO = Pattern.compile("(?:true|false|\\$\\{([A-Za-z0-9_.-]+):(?:true|false)})");
    /** Sin valor por omision a proposito (D30): que falte lo decide su propia guardia; mal escrito no arranca nunca. */
    private static final Pattern SIN_OMISION = Pattern.compile("\\$\\{([A-Z0-9_]+_HABILITAD[OA]S?):?}");

    private final Log log;

    public InterruptoresEstrictos(DeferredLogFactory logs) {
        this.log = logs.getLog(InterruptoresEstrictos.class);
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        Map<String, String> efectivos = new TreeMap<>();
        var malos = new TreeSet<String>();
        for (var fuente : entorno.getPropertySources()) {
            if (!(fuente instanceof EnumerablePropertySource<?> declarada)) {
                continue;
            }
            for (String propiedad : declarada.getPropertyNames()) {
                if (NUESTRAS.matcher(propiedad).matches()) {
                    revisar(entorno, propiedad, String.valueOf(declarada.getProperty(propiedad)), efectivos, malos);
                }
            }
        }
        if (!malos.isEmpty()) {
            // Nombres y no valores: en una variable mal cargada puede haber quedado pegada una clave.
            throw new IllegalStateException(
                    "Interruptores con un valor que no es exactamente true o false (sin espacios, sin"
                            + " mayusculas, sin comillas y no vacio): " + String.join(", ", malos));
        }
        efectivos.forEach((propiedad, valor) -> log.info("interruptor " + propiedad + "=" + valor));
    }

    private static void revisar(
            ConfigurableEnvironment entorno,
            String propiedad,
            String declarado,
            Map<String, String> efectivos,
            TreeSet<String> malos) {
        var conOmision = DECLARADO.matcher(declarado);
        var sinOmision = SIN_OMISION.matcher(declarado);
        boolean obligada = conOmision.matches();
        if (!obligada && !sinOmision.matches()) {
            return;
        }
        String variable = obligada ? conOmision.group(1) : sinOmision.group(1);
        String efectivo = leer(entorno, propiedad, "");
        // La variable se mira aparte: otra fuente puede taparla en este perfil y dejarla mal cargada sin que se note.
        String cargada = variable == null ? null : leer(entorno, variable, null);
        if (valido(efectivo, !obligada) && (cargada == null || valido(cargada, !obligada))) {
            efectivos.put(propiedad, efectivo.isEmpty() ? "(sin valor)" : efectivo);
        } else {
            malos.add(variable == null ? propiedad : variable + " (" + propiedad + ")");
        }
    }

    /** Un valor con un marcador sin resolver («abc${x}») haria que Spring lo repita entero en su error: aca es solo «malo». */
    private static String leer(ConfigurableEnvironment entorno, String nombre, String siFalta) {
        try {
            return entorno.getProperty(nombre, String.class, siFalta);
        } catch (IllegalArgumentException sinResolver) {
            return "(sin resolver)";
        }
    }

    private static boolean valido(String valor, boolean admiteVacio) {
        return "true".equals(valor) || "false".equals(valor) || (admiteVacio && valor.isEmpty());
    }
}
