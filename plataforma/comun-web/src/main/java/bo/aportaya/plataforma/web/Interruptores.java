package bo.aportaya.plataforma.web;

import java.util.Arrays;
import java.util.Set;
import org.springframework.core.env.Environment;

/**
 * Una sola forma de leer un interruptor en las guardas de arranque: la misma que usa Spring, sin arreglar nada.
 *
 * <p>Una guarda que «entiende» de mas miente. Si recorta espacios o acepta {@code 1}, da por encendido algo que Spring no
 * encendio: el proceso arranca, dice que todo esta bien y el componente no existe.
 */
public final class Interruptores {

    /** Los unicos perfiles donde se admite un arranque incompleto. */
    private static final Set<String> SIN_DINERO_REAL = Set.of("local", "test", "staging");

    private Interruptores() {}

    /**
     * Igual que {@code @ConditionalOnProperty(havingValue = "true")}: ese texto, sin importar mayusculas y sin recortar. Pide el
     * valor como {@code String}: convertido a {@code boolean}, {@code on} y {@code 1} tambien darian verdadero.
     */
    public static boolean encendido(String valor) {
        return "true".equalsIgnoreCase(valor);
    }

    /**
     * Todo lo que no se reconoce es produccion: sin perfil, con uno mal escrito ({@code prod}) o con uno conocido y otro que no.
     */
    public static boolean esProduccion(Environment entorno) {
        String[] activos = entorno.getActiveProfiles();
        return activos.length == 0 || !Arrays.stream(activos).allMatch(SIN_DINERO_REAL::contains);
    }
}
