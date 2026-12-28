package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        for (int persona = 0; persona < 25; persona++) {
            usuario = fixtura.usuario();
            cuenta = uif.cuentaBilletera(usuario, "USD");
            for (int i = 0; i < 12; i++) {
                // Variado y siempre igual: montos chicos y, uno de cada cuatro, cerca o por encima del umbral.
                int n = persona * 7919 + i * 104729;
                String monto = (n % 4 == 0 ? 900 + n % 3001 : 50 + n % 503) + ".00";
                confirmar(TIPOS[n / 4 % TIPOS.length], monto, i * 2 / 3);
            }
        }
        int esperados = anunciados() - ajenos;
        assertThat(esperados).as("se cruzan umbrales de verdad").isGreaterThan(25);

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
