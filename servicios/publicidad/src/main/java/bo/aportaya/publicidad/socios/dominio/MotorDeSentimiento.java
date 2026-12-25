package bo.aportaya.publicidad.socios.dominio;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CU-150 · sentimiento POR REGLAS (D3), sin IA ni proveedor externo: el texto no sale del sistema. Normaliza como
 * {@code publicidad.normalizar_busqueda} (minusculas, sin acentos), parte en clausulas por la puntuacion, busca los
 * terminos de {@code termino_sentimiento} (frases antes que palabras) y suma su peso con su signo. Negacion simple:
 * «no» o «nunca» hasta tres palabras antes, DENTRO de la misma clausula, invierte el signo («no me gusto, llego tarde»:
 * el «no» no alcanza a «tarde»). Puntaje > 0 POSITIVA, < 0 NEGATIVA, 0 NEUTRA. Sin texto decide por estrellas: 4–5
 * POSITIVA, 3 NEUTRA, 1–2 NEGATIVA.
 */
public final class MotorDeSentimiento {

    public enum Polaridad {
        POSITIVA,
        NEUTRA,
        NEGATIVA
    }

    public record Termino(String termino, String polaridad, int peso) {}

    /** Un termino encontrado sin negar, para «terminos frecuentes». */
    public record Mencion(String termino, String polaridad) {}

    public record Resultado(Polaridad polaridad, int puntaje, List<Mencion> menciones) {}

    private static final Set<String> NEGADORES = Set.of("no", "nunca");
    private static final int VENTANA_DE_NEGACION = 3;

    private final List<List<String>> terminos;
    private final List<Termino> originales;

    public MotorDeSentimiento(List<Termino> terminos) {
        this.originales = terminos.stream()
                .sorted(Comparator.comparingInt(
                                (Termino t) -> palabras(normalizar(t.termino())).size())
                        .reversed())
                .toList();
        this.terminos =
                originales.stream().map(t -> palabras(normalizar(t.termino()))).toList();
    }

    public Resultado clasificar(String texto, int estrellas) {
        if (texto == null || texto.isBlank()) {
            Polaridad p = estrellas >= 4 ? Polaridad.POSITIVA : estrellas == 3 ? Polaridad.NEUTRA : Polaridad.NEGATIVA;
            return new Resultado(p, 0, List.of());
        }
        int puntaje = 0;
        List<Mencion> menciones = new ArrayList<>();
        for (String clausula : normalizar(texto).split("[^a-z0-9 ]+")) {
            List<String> ps = palabras(clausula);
            for (int i = 0; i < ps.size(); ) {
                int encontrado = -1;
                for (int t = 0; t < terminos.size() && encontrado < 0; t++) {
                    if (coincide(ps, i, terminos.get(t))) {
                        encontrado = t;
                    }
                }
                if (encontrado < 0) {
                    i++;
                    continue;
                }
                Termino t = originales.get(encontrado);
                int signo = "POSITIVA".equals(t.polaridad()) ? 1 : -1;
                boolean negado = !NEGADORES.contains(terminos.get(encontrado).get(0)) && negado(ps, i);
                if (negado) {
                    signo = -signo;
                } else {
                    menciones.add(new Mencion(t.termino(), t.polaridad()));
                }
                puntaje += signo * t.peso();
                i += terminos.get(encontrado).size();
            }
        }
        Polaridad p = puntaje > 0 ? Polaridad.POSITIVA : puntaje < 0 ? Polaridad.NEGATIVA : Polaridad.NEUTRA;
        return new Resultado(p, puntaje, List.copyOf(menciones));
    }

    /** Minusculas y sin acentos (NFD sin marcas), como {@code unaccent} + {@code lower} de la base. */
    public static String normalizar(String texto) {
        String sinMarcas = Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinMarcas.toLowerCase(Locale.ROOT);
    }

    private static List<String> palabras(String s) {
        return Arrays.stream(s.trim().split("\\s+")).filter(p -> !p.isEmpty()).toList();
    }

    private static boolean coincide(List<String> ps, int desde, List<String> termino) {
        if (desde + termino.size() > ps.size()) {
            return false;
        }
        for (int k = 0; k < termino.size(); k++) {
            if (!ps.get(desde + k).equals(termino.get(k))) {
                return false;
            }
        }
        return true;
    }

    private static boolean negado(List<String> ps, int i) {
        for (int k = Math.max(0, i - VENTANA_DE_NEGACION); k < i; k++) {
            if (NEGADORES.contains(ps.get(k))) {
                return true;
            }
        }
        return false;
    }
}
