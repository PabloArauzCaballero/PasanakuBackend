package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Quien sale de un grupo no puede dejar una cuota vencida. Lo exigen los dos caminos que existen: el retiro (AP-CU65-06) y el
 * traspaso (AP-CU64). Esta prueba es la lista cerrada: si aparece otro lugar que saque a alguien (una expulsion, un reemplazo),
 * falla hasta que ese camino tambien lo exija y se agregue aca.
 */
class SalidasDelGrupoTest {

    private static final Pattern SALIDA = Pattern.compile(
            "PARTICIPANTE\\.ESTADO,\\s*\"(RETIRADO|EXPULSADO|REEMPLAZADO)\""
                    + "|UPDATE\\s+(grupos\\.)?participante\\b[^;]*?estado\\s*=\\s*('(RETIRADO|EXPULSADO|REEMPLAZADO)'|\\?)",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    @Test
    @DisplayName(
            "solo el retiro y el traspaso sacan a alguien de un grupo; los dos miran antes si tiene una cuota vencida")
    void soloDosCaminos() throws IOException {
        Path codigo = Path.of("src/main/java");
        try (var archivos = Files.walk(codigo)) {
            var quienes = archivos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> SALIDA.matcher(leer(p)).find())
                    .map(p -> p.getFileName().toString())
                    .sorted()
                    .toList();
            assertThat(quienes).containsExactly("RetiroRepositorio.java", "TraspasoRepositorio.java");
        }
        Path paquete = codigo.resolve("bo/aportaya/grupos");
        assertThat(leer(paquete.resolve("web/GruposController.java")))
                .contains("cu65.solicitar(", "pagosParaIrse(participanteId)", "saliente.vencido()");
        assertThat(leer(paquete.resolve("web/RutasDelGrupo.java"))).contains("estadoDePagosSiResponde(participanteId)");
        assertThat(leer(paquete.resolve("aplicacion/CU65Retirarse.java"))).contains("EvaluacionDeRetiro.de(");
    }

    private static String leer(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
