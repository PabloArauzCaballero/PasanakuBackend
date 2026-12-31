package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/** ALR-20 · cuenta los requerimientos por vencer, y solo las alarmas pueden llamar a la funcion. */
class CU45AlarmaDePlazoTest extends BaseDeRespuestaAAutoridad {

    @Test
    @DisplayName(
            "Dado un oficio que vence manana y otro en cinco dias · Cuando corre la alarma · Entonces cuenta solo el primero, hasta que sale")
    void laAlarmaAvisaAntesDelPlazo() throws IOException {
        int antes = porVencer();
        UUID urgente = registrar(prepara, OffsetDateTime.now(ZoneOffset.UTC).plusDays(1));
        assertThat(porVencer()).isEqualTo(antes + 1);

        comoServicio(() -> acciones().prepararRespuesta(urgente, URL, HUELLA, prepara));
        assertThat(porVencer()).as("falta la segunda firma: sigue avisando").isEqualTo(antes + 1);

        comoServicio(() -> acciones().aprobarRespuesta(urgente, URL, HUELLA, aprueba));
        assertThat(porVencer()).isEqualTo(antes);
    }

    @Test
    @DisplayName("rls: la alarma lee por una funcion que solo cuenta, y ningun servicio puede llamarla")
    void soloLasAlarmasCuentan() {
        assertThat(dslFixtura
                        .fetchSingle(
                                """
                                SELECT count(*) FROM pg_roles
                                 WHERE rolname LIKE 'svc\\_%'
                                   AND has_function_privilege(oid, 'aportes.fn_ops_requerimientos_por_vencer(integer)', 'EXECUTE')
                                """)
                        .get(0, Integer.class))
                .isZero();
    }

    /** El detector tal como esta en el archivo de alarmas, con el umbral declarado ahi. */
    @SuppressWarnings("unchecked")
    private static int porVencer() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        Map<String, Object> alarmas = new Yaml().load(Files.readString(raiz.resolve("despliegue/alertas/reglas.yml")));
        String detector = ((List<Map<String, Object>>) alarmas.get("reglas"))
                .stream()
                        .filter(r -> "requerimiento_por_vencer".equals(r.get("nombre")))
                        .map(r -> (String) r.get("detector"))
                        .findFirst()
                        .orElseThrow();
        Object horas = ((Map<String, Object>) alarmas.get("parametros")).get("requerimiento_horas");
        return dslFixtura
                .fetchSingle(detector.replace(":requerimiento_horas", String.valueOf(horas)))
                .get(0, Integer.class);
    }
}
