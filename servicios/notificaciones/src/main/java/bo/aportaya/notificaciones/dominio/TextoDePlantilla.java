package bo.aportaya.notificaciones.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * L11 · The text of a proposed version: language, optional subject, body and the variables it declares. Pure.
 *
 * <p>The declared variables must be EXACTLY the {@code {{marks}}} of subject and body (AP-CU80-12): a declared variable
 * that the text never uses hides a typo, and a mark without declaration fails at render time, in front of a person
 * that is being told about their money (see {@link PlantillaRenderizada}).
 */
public record TextoDePlantilla(String idioma, String asunto, String cuerpo, Map<String, String> variables) {

    public TextoDePlantilla {
        variables = Map.copyOf(variables);
    }

    public record Variable(String nombre, String tipo) {}

    /** From the request list; a repeated name is itself an inconsistency. */
    public static TextoDePlantilla de(String idioma, String asunto, String cuerpo, List<Variable> declaradas) {
        Set<String> nombres = new LinkedHashSet<>();
        for (Variable v : declaradas) {
            if (!nombres.add(v.nombre())) {
                throw inconsistentes("La variable " + v.nombre() + " esta declarada dos veces.");
            }
        }
        return new TextoDePlantilla(
                idioma,
                asunto == null || asunto.isBlank() ? null : asunto,
                cuerpo,
                declaradas.stream().collect(Collectors.toMap(Variable::nombre, Variable::tipo)));
    }

    public void validar() {
        Set<String> usadas = new LinkedHashSet<>(PlantillaRenderizada.variablesDe(asunto == null ? "" : asunto));
        usadas.addAll(PlantillaRenderizada.variablesDe(cuerpo));
        if (!usadas.equals(variables.keySet())) {
            Set<String> sinDeclarar = new LinkedHashSet<>(usadas);
            sinDeclarar.removeAll(variables.keySet());
            Set<String> sinUsar = new LinkedHashSet<>(variables.keySet());
            sinUsar.removeAll(usadas);
            throw new ErrorDeNegocio(
                    CodigoError.de(80, 12),
                    "Las variables declaradas no coinciden con las marcas del texto.",
                    Map.of("sinDeclarar", List.copyOf(sinDeclarar), "sinUsar", List.copyOf(sinUsar)));
        }
    }

    /**
     * The seeds' shape ({@code {"nombre": "tipo"}}). Names and types are already restricted by the contract
     * ({@code ^[a-zA-Z0-9_.]{1,40}$} and an enum), so they need no escaping; they are checked again here anyway.
     */
    public String variablesComoJson() {
        return variables.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> "\"" + seguro(e.getKey()) + "\": \"" + seguro(e.getValue()) + "\"")
                .collect(Collectors.joining(", ", "{", "}"));
    }

    private static String seguro(String valor) {
        if (!valor.matches("[a-zA-Z0-9_.]{1,40}")) {
            throw inconsistentes("Nombre o tipo de variable fuera de contrato.");
        }
        return valor;
    }

    private static ErrorDeNegocio inconsistentes(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(80, 12), mensaje);
    }
}
