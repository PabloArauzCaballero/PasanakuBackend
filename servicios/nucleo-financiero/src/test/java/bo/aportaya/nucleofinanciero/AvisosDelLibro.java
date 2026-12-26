package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** Lo que las pruebas miran del aviso {@code transaccion_aplicada}, y un umbral vigente mientras corre un bloque. */
final class AvisosDelLibro {

    private static final String TIPO = "nucleo_financiero.transaccion_aplicada";

    private AvisosDelLibro() {}

    static int total(DSLContext dsl) {
        return dsl.fetchOne("SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo = ?", TIPO)
                .get(0, Integer.class);
    }

    /** Un solo aviso de esa transaccion, y su carga es el identificador y nada mas. */
    static void verificarUno(DSLContext dsl, UUID transaccionId) {
        var avisos = dsl.fetch(
                        "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        TIPO,
                        transaccionId)
                .getValues(0, String.class);
        assertThat(avisos).containsExactly("{\"transaccionId\": \"" + transaccionId + "\"}");
        assertThat(camposDelPacto())
                .as("lo que promete el pacto con cumplimiento")
                .containsExactly("transaccionId");
    }

    private static List<String> camposDelPacto() {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        try {
            var pacto = new ObjectMapper()
                    .readTree(Files.readString(
                            raiz.resolve("contratos/pactos/nucleo-financiero-cumplimiento-transaccion-aplicada.json")));
            assertThat(pacto.path("tipo").asText()).isEqualTo(TIPO);
            List<String> campos = new ArrayList<>();
            pacto.path("campos").fieldNames().forEachRemaining(campos::add);
            return campos;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Valor SINTETICO de prueba: un umbral minimo que cualquier operacion alcanza. */
    static void conUmbral(DSLContext dsl, String formulario, String concepto, Runnable bloque) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO catalogo.umbral_reporte_uif
                    (id, formulario, inciso, concepto_operacion, es_acumulado, umbral_usd, ventana_dias_calendario,
                     exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa, vigente_desde, activo)
                VALUES (?, ?, 'z', ?, true, 1, 3, true, true, 'Prueba sintetica', current_date - 1, true)
                """,
                id,
                formulario,
                concepto);
        try {
            bloque.run();
        } finally {
            dsl.execute("DELETE FROM catalogo.umbral_reporte_uif WHERE id = ?", id);
        }
    }
}
