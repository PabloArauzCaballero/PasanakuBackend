package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que Contabilidad mira antes de completar billeteras: la consulta tiene que ver lo mismo que el trabajo que las completa. */
class CU24DiagnosticoDeBilleterasTest extends BaseDeEntregas {

    private static final String ARCHIVO = "despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql";

    private static String entre(String desde, String hasta) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(ARCHIVO))) {
            raiz = raiz.getParent();
        }
        String sql = Files.readString(raiz.resolve(ARCHIVO)).replace("2.1.02", MAPEO.get("POZO_GRUPO.BOB"));
        int inicio = sql.indexOf(desde);
        assertThat(inicio).as("la consulta sigue en el archivo").isNotNegative();
        return sql.substring(inicio + desde.length(), sql.indexOf(hasta, inicio));
    }

    private static List<UUID> pendientes() throws IOException {
        return dslFixtura
                .fetch(entre("CREATE TEMP VIEW pendientes AS", "BEGIN TRANSACTION"))
                .getValues("asiento_id", UUID.class);
    }

    private static List<UUID> repetidos() throws IOException {
        String bloque = entre("\\echo '4)", "ROLLBACK;");
        return dslFixtura.fetch(bloque.substring(bloque.indexOf("SELECT"))).getValues("origen_id", UUID.class);
    }

    @Test
    @DisplayName(
            "cuadre: un pago nuevo sin movimiento figura aunque el primero, ya devuelto, lo tuviera; el contra-asiento no")
    void trasUnaDevolucion() throws IOException {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var primero = entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));
        var devuelta = devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"));
        assertThat(pendientes())
                .doesNotContain(
                        primero.asientoId().orElseThrow(), devuelta.asientoId().orElseThrow());

        UUID segundo = soloAsentar(pago(id, a.grupo(), 2, "500.00", "0.00"));

        assertThat(pendientes())
                .contains(segundo)
                .doesNotContain(
                        primero.asientoId().orElseThrow(), devuelta.asientoId().orElseThrow());
        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).contains(segundo);
        assertThat(repetidos())
                .as("pagar de nuevo lo que el banco devolvio no es repetir")
                .doesNotContain(id);
    }

    @Test
    @DisplayName("rechaza: la misma entrega, o la misma cobertura, asentada dos veces se lista para Contabilidad")
    void asentadaDosVeces() throws IOException {
        var a = conPozo("500.00");
        UUID una = UUID.randomUUID();
        UUID entregada = UUID.randomUUID();
        UUID cubierta = UUID.randomUUID();
        soloAsentar(entrega(una, a.grupo(), "10.00", "0.00"));
        for (int i = 0; i < 2; i++) {
            soloAsentar(entrega(entregada, a.grupo(), "20.00", "0.00"));
            soloAsentar(cobertura(cubierta, a.grupo(), "5.00"));
        }

        assertThat(repetidos()).contains(entregada, cubierta).doesNotContain(una);
    }
}
