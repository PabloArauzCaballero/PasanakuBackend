package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 171 · un caso de uso nuevo que calcule una clave o abra una transaccion dentro de otra tiene que pedir turno. */
class TodoLoQuePideTurnoTest {

    private static final Pattern LO_PIDE = Pattern.compile(
            "hasheador\\s*(\\.|::)\\s*(hashear|coincide)|desafio\\.(emitir|validar)\\(|intentos\\.exigir\\(|emitirYEnviar\\(|invitador\\.invitar\\(");

    /** Piezas que corren dentro de un caso de uso que ya lo pidio, y la siembra, que corre sola al arrancar. */
    private static final Set<String> ADENTRO_DE_OTRO = Set.of(
            "CredencialSenuelo.java",
            "CU194AccesoDeOperador.java",
            "TripleFactorSuperAdmin.java",
            "EmisorDeInvitaciones.java",
            "SembrarOperadores.java",
            "ReglasDeClaveNueva.java");

    @Test
    @DisplayName("barrido: todo caso de uso que calcula una clave o anida transacciones lleva @ConTurno")
    void ningunoSinTurno() throws IOException {
        try (var archivos = Files.walk(Path.of("src/main/java/bo/aportaya/identidad/aplicacion"))) {
            List<String> sinTurno = archivos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> LO_PIDE.matcher(leer(p)).find())
                    .filter(p -> !leer(p).contains("@ConTurno") && !leer(p).contains("turnos.con("))
                    .map(p -> p.getFileName().toString())
                    .filter(nombre -> !ADENTRO_DE_OTRO.contains(nombre))
                    .toList();
            assertThat(sinTurno).isEmpty();
        }
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
