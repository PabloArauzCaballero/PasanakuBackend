package bo.aportaya.identidad.dominio;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * CU-197 · La lista de a quien invitar por rol: {@code ROL=correo}, una por linea o separadas por coma. {@code #} abre un
 * comentario.
 *
 * <p>{@code *=persona@dominio} invita a un alias de esa casilla por cada rol raiz ({@link RolesParaPersonalInterno#RAIZ})
 * que no tenga su propia linea; las especialidades solo se siembran si tienen la suya:
 * {@code persona+super_admin@dominio}, {@code persona+tesoreria@dominio}, etc.
 *
 * <p>Los errores nombran la linea y nunca el correo: el mensaje termina en un log.
 */
public final class ListaDeSiembra {

    private static final String TODOS = "*";
    private static final Pattern CORREO = Pattern.compile("[^@\\s,;='\"<>]+@[^@\\s,;='\"<>]+\\.[^@\\s,;='\"<>]+");
    private static final int LARGO_DEL_CORREO = 150;

    private ListaDeSiembra() {}

    /** Correo por rol, en el orden de {@code rolesInternos}. Lanza si algo no se entiende: no se siembra a medias. */
    public static Map<String, String> leer(String texto, List<String> rolesInternos) {
        Map<String, String> pedidos = new LinkedHashMap<>();
        int numero = 0;
        for (String linea : texto.split("[\\n,]")) {
            numero++;
            int comentario = linea.indexOf('#');
            String limpia = (comentario >= 0 ? linea.substring(0, comentario) : linea).strip();
            if (limpia.isEmpty()) {
                continue;
            }
            int igual = limpia.indexOf('=');
            String rol = igual < 0 ? "" : limpia.substring(0, igual).strip().toUpperCase(Locale.ROOT);
            String correo = limpia.substring(igual + 1).strip().toLowerCase(Locale.ROOT);
            exigir(igual > 0, numero, "se espera ROL=correo");
            exigir(TODOS.equals(rol) || rolesInternos.contains(rol), numero, "ese rol no es del personal interno");
            exigir(CORREO.matcher(correo).matches(), numero, "el correo no tiene forma de correo");
            exigir(pedidos.put(rol, correo) == null, numero, "ese rol ya estaba en la lista");
        }
        String casilla = pedidos.remove(TODOS);
        Map<String, String> porRol = new LinkedHashMap<>();
        for (String rol : rolesInternos) {
            boolean conAlias = casilla != null && RolesParaPersonalInterno.RAIZ.contains(rol);
            String correo = pedidos.getOrDefault(rol, conAlias ? alias(casilla, rol) : null);
            if (correo != null) {
                porRol.put(rol, correo);
            }
        }
        Set<String> distintos = new TreeSet<>(porRol.values());
        if (distintos.size() != porRol.size()) {
            throw new IllegalArgumentException("La lista de siembra repite un correo: cada rol necesita el suyo");
        }
        if (distintos.stream().anyMatch(correo -> correo.length() > LARGO_DEL_CORREO)) {
            throw new IllegalArgumentException("La lista de siembra tiene un correo demasiado largo");
        }
        return porRol;
    }

    static String alias(String casilla, String rol) {
        int arroba = casilla.indexOf('@');
        return casilla.substring(0, arroba) + "+" + rol.toLowerCase(Locale.ROOT) + casilla.substring(arroba);
    }

    private static void exigir(boolean cumple, int linea, String motivo) {
        if (!cumple) {
            throw new IllegalArgumentException("Lista de siembra, linea " + linea + ": " + motivo);
        }
    }
}
