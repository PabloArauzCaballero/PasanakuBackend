package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 171 · un caso de uso nuevo que calcule una clave o abra una transaccion dentro de otra tiene que pedir turno. */
class TodoLoQuePideTurnoTest {

    private static final Pattern LO_PIDE = Pattern.compile(
            "hasheador\\s*(\\.|::)\\s*(hashear|coincide)|desafio\\.(emitir\\w*|validar\\w*)\\(|intentos\\.exigir\\(|emitirYEnviar\\(|invitador\\.invitar\\(|codigos\\.mandar\\(");

    /** Un metodo con sus anotaciones: el formato de la casa lo abre y lo cierra con cuatro espacios. */
    private static final Pattern METODO = Pattern.compile(
            "((?:^    @[^\\n]*\\n)*)^    ((?:[\\w<>\\[\\].,?]+ )*)(\\w+)\\([^;{}]*\\{\\n.*?^    \\}$",
            Pattern.MULTILINE | Pattern.DOTALL);

    /** Piezas que corren dentro de un caso de uso que ya lo pidio, y la siembra, que corre sola al arrancar. */
    private static final Set<String> ADENTRO_DE_OTRO = Set.of(
            "CodigoDeConfirmacion.java",
            "CredencialSenuelo.java",
            "IngresoDePersona.java",
            "CU194AccesoDeOperador.java",
            "TripleFactorSuperAdmin.java",
            "EmisorDeInvitaciones.java",
            "SembrarOperadores.java",
            "ReglasDeClaveNueva.java");

    @Test
    @DisplayName(
            "barrido: todo caso de uso que calcula una clave o anida transacciones lleva @ConTurno, metodo por metodo")
    void ningunoSinTurno() throws IOException {
        try (var archivos = Files.walk(Path.of("src/main/java/bo/aportaya/identidad/aplicacion"))) {
            List<String> sinTurno = archivos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !ADENTRO_DE_OTRO.contains(p.getFileName().toString()))
                    .flatMap(p -> sinTurno(leer(p)).map(m -> p.getFileName() + " " + m))
                    .toList();
            assertThat(sinTurno).isEmpty();
        }
    }

    @Test
    @DisplayName("barrido: se detecta la anotacion que falta en un solo metodo, aunque otro del mismo archivo la tenga")
    void miraCadaMetodo() {
        String clase =
                """
                class Ejemplo {
                    @ConTurno
                    public void verificar() {
                        desafio.validar(a, b, c);
                    }

                    public void abrir(int corto) {
                        abrir(corto, 1);
                    }

                    public void abrir(int corto, int largo) {
                        porDentro();
                    }

                    private void porDentro() {
                        desafio.emitirPorCorreo(a, b);
                    }

                    public void leer() {
                        return;
                    }
                }
                """;
        assertThat(sinTurno(clase)).containsExactly("abrir", "abrir");
    }

    private record Metodo(String nombre, boolean privado, String texto) {
        boolean pideTurno() {
            return texto.contains("@ConTurno") || texto.contains("turnos.con(");
        }

        boolean llamaA(String otro) {
            return Pattern.compile("(?<![\\w.])" + otro + "\\(")
                    .matcher(texto.substring(texto.indexOf('{') + 1))
                    .find();
        }
    }

    /** Los metodos no privados que lo necesitan, ellos o los que llaman dentro de su clase, y no lo piden. */
    private static Stream<String> sinTurno(String fuente) {
        List<Metodo> metodos = METODO.matcher(fuente)
                .results()
                .map(m -> new Metodo(m.group(3), m.group(2).contains("private"), m.group()))
                .toList();
        Set<String> loNecesitan = new HashSet<>();
        int antes;
        do {
            antes = loNecesitan.size();
            metodos.stream()
                    .filter(m -> LO_PIDE.matcher(m.texto()).find()
                            || loNecesitan.stream().anyMatch(m::llamaA))
                    .map(Metodo::nombre)
                    .forEach(loNecesitan::add);
        } while (loNecesitan.size() > antes);
        return metodos.stream()
                .filter(m -> !m.privado() && loNecesitan.contains(m.nombre()) && !m.pideTurno())
                .map(Metodo::nombre);
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
