package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-11 mira una lista de eventos escrita en SQL; los que nucleo escucha estan en Java. Si se separan, algo queda sin vigilar. */
class AlarmasDeDineroContratoTest {

    @Test
    @DisplayName(
            "ALR-11 vigila los mismos pedidos de dinero que nucleo escucha: ni uno menos, ni uno que nadie consume")
    void losPedidosDeDineroSonLosQueNucleoEscucha() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        String sql = Files.readString(raiz.resolve("sql/40_reglas/restricciones.sql"));
        String funcion = sql.substring(sql.indexOf("FUNCTION fn_ops_pedidos_de_dinero_sin_aplicar"));
        funcion = funcion.substring(0, funcion.indexOf("$$ LANGUAGE"));
        Set<String> vigilados = new TreeSet<>();
        Matcher v = Pattern.compile("'((?:aportes|entregas|garantia|tarifas)\\.[a-z_]+)'")
                .matcher(funcion);
        while (v.find()) {
            vigilados.add(v.group(1));
        }
        Set<String> escuchados = new TreeSet<>();
        Path consumo = raiz.resolve("servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/consumo");
        for (String oyente : List.of("Asientos", "ComisionDevuelta", "Aportes", "Reembolsos", "DevolucionDelFondo")) {
            Matcher e = Pattern.compile("\"aportaya\\.([a-z_]+\\.[a-z_]+)\"")
                    .matcher(Files.readString(consumo.resolve("ConsumidorDe" + oyente + "Kafka.java")));
            while (e.find()) {
                escuchados.add(e.group(1));
            }
        }
        assertThat(vigilados).isEqualTo(escuchados);
    }
}
