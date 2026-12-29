package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La consulta que se corre antes de desplegar dice lo mismo que despues crea la primera corrida. */
class PrimeraCorridaRepositorioTest extends EscenarioDeUmbrales {

    private static final String[] TIPOS = {"RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "DEVOLUCION"};
    private static final String REGISTROS = "SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante";

    @Test
    @DisplayName("anuncia exactamente los formularios que despues se crean, y al terminar no anuncia ninguno mas")
    void anunciaLosQueCrea() throws IOException {
        int ajenos = anunciados();
        var azar = new SplittableRandom(125);
        for (int persona = 0; persona < 25; persona++) {
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            for (int i = 0; i < 12; i++) {
                String monto = (azar.nextInt(4) == 0 ? 900 + azar.nextInt(3000) : 50 + azar.nextInt(500)) + ".00";
                confirmar(TIPOS[azar.nextInt(TIPOS.length)], monto, i * 2 / 3);
            }
        }
        int esperados = anunciados() - ajenos;
        assertThat(esperados).as("el azar cruza umbrales de verdad").isGreaterThan(25);

        int antes = contar(REGISTROS);
        var corrida = puestaAlDia();
        while (corrida.ejecutar().recuperadas() > 0) {
            // cada corrida tiene un tope de paginas
        }
        assertThat(contar(REGISTROS) - antes).isEqualTo(esperados);
        assertThat(anunciados()).isEqualTo(ajenos);
    }

    /** La fila TOTAL de la primera consulta del archivo. */
    private static int anunciados() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("despliegue/ensayos"))) {
            raiz = raiz.getParent();
        }
        String archivo = Files.readString(raiz.resolve("despliegue/ensayos/formularios_primera_corrida.sql"));
        String consulta = archivo.substring(archivo.indexOf("WITH RECURSIVE"), archivo.indexOf("-- Lo que la primera"));
        return dslFixtura.fetch(consulta.strip().replaceFirst(";$", "")).stream()
                .filter(f -> "TOTAL".equals(f.get("mes")))
                .findFirst()
                .orElseThrow()
                .get("formularios_nuevos", Integer.class);
    }
}
