package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Que lee cada alarma: solo lectura, sobre tablas que existen, sin dejar un servicio afuera ni nombrar personas. */
class AlarmasDetectoresContratoTest {

    private static final Pattern ESCRITURA =
            Pattern.compile("(?i)\\b(insert|update|delete|drop|alter|truncate|create|grant|revoke|copy)\\b");
    private static final Pattern PARAMETRO = Pattern.compile("(?<![:\\w]):([a-z_]+)\\b");
    private static final Pattern TABLA = Pattern.compile("\\b([a-z_]+)\\.([a-z_]+)\\b");

    @Test
    @DisplayName("rechaza: los detectores solo leen, usan parametros declarados y tablas que existen en el esquema")
    void detectoresDeSoloLectura() throws IOException {
        Set<String> declarados = ((Map<?, ?>) ReglasDeAlarma.CONFIG.get("parametros"))
                .keySet().stream().map(String::valueOf).collect(Collectors.toSet());
        Set<String> tablas = TablasDelEsquema.leer(ReglasDeAlarma.RAIZ);
        List<String> faltas = new ArrayList<>();
        for (Map<String, Object> r : ReglasDeAlarma.de(null)) {
            for (String clave : List.of("detector", "evidencia")) {
                String sql = String.valueOf(r.get(clave));
                if (sql.startsWith("@")) {
                    continue;
                }
                if (!sql.strip().toLowerCase(java.util.Locale.ROOT).startsWith("select")) {
                    faltas.add(r.get("id") + "." + clave + ": no empieza con SELECT");
                }
                if (ESCRITURA.matcher(sql).find()) {
                    faltas.add(r.get("id") + "." + clave + ": contiene una palabra de escritura");
                }
                Matcher p = PARAMETRO.matcher(sql);
                while (p.find()) {
                    if (!declarados.contains(p.group(1))) {
                        faltas.add(r.get("id") + "." + clave + ": parametro :" + p.group(1) + " sin declarar");
                    }
                }
                // Lo que va entre comillas es un valor (el tipo de un evento), no una tabla.
                Matcher t = TABLA.matcher(sql.replaceAll("'[^']*'", "''"));
                while (t.find()) {
                    String referencia = t.group(1) + "." + t.group(2);
                    if (esEsquemaDeServicio(t.group(1)) && !tablas.contains(referencia)) {
                        faltas.add(r.get("id") + "." + clave + ": la tabla " + referencia + " no existe en sql/");
                    }
                }
            }
        }
        assertThat(faltas).isEmpty();
    }

    @Test
    @DisplayName(
            "reserva: la alarma del control de operaciones solo cuenta; no nombra personas, operaciones ni importes")
    void elControlDeOperacionesNoIdentifica() throws IOException {
        var regla = ReglasDeAlarma.todas().stream()
                .filter(r -> "ALR-07".equals(r.get("id")))
                .findFirst()
                .orElseThrow();
        assertThat(List.of(regla.get("responsable_rol"), regla.get("escalamiento_rol")))
                .as("no sale de Cumplimiento")
                .containsExactly("OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER");
        assertThat(String.valueOf(regla.get("evidencia")).strip().split("\\s+FROM\\s+"))
                .as("lee solo la función, y de ella solo conteos y desde cuándo rigen los umbrales")
                .containsExactly(
                        "SELECT sin_registro, sin_medir, sin_recibir, anteriores AS anteriores_informativo, umbrales_desde",
                        "aportes.fn_ops_control_de_operaciones(:uif_dias, :uif_pendiente_horas, :uif_sin_recibir_minutos)");
        assertThat(Files.readString(ReglasDeAlarma.RAIZ.resolve("sql/40_reglas/restricciones.sql")))
                .contains(
                        "RETURNS TABLE (sin_registro BIGINT, sin_medir BIGINT, sin_recibir BIGINT, anteriores BIGINT, umbrales_desde DATE)");
        assertThat(String.valueOf(regla.get("evento_notificable")).toLowerCase(java.util.Locale.ROOT))
                .doesNotContain("uif", "umbral", "sospech");
    }

    @Test
    @DisplayName("reserva: las alarmas del cribado de personas solo cuentan y no salen de Cumplimiento")
    void lasDelCribadoNoIdentifican() {
        for (String id : List.of("ALR-40", "ALR-42")) {
            var regla = ReglasDeAlarma.todas().stream()
                    .filter(r -> id.equals(r.get("id")))
                    .findFirst()
                    .orElseThrow();
            String evidencia = String.valueOf(regla.get("evidencia"));
            assertThat(evidencia).doesNotContain("usuario_id", "monto", "left(", "r.formulario");
            assertThat(evidencia.strip())
                    .as("un motivo y un conteo, por la funcion que solo cuenta")
                    .isEqualTo(
                            "ALR-40".equals(id)
                                    ? "SELECT 'fuera_de_reporte' AS motivo, cuantos, desde FROM aportes.fn_ops_registros_fuera_de_reporte()"
                                    : "SELECT 'control_apagado' AS motivo, cuantos FROM aportes.fn_ops_controles_apagados()");
            assertThat(List.of(regla.get("responsable_rol"), regla.get("escalamiento_rol")))
                    .as(id + " no sale de Cumplimiento")
                    .containsExactly("OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER");
        }
    }

    @Test
    @DisplayName("reserva: la alarma del recorrido a medias solo cuenta y no sale de Cumplimiento ni de la plataforma")
    void elRecorridoAMediasNoIdentifica() {
        var regla = ReglasDeAlarma.todas().stream()
                .filter(r -> "ALR-08".equals(r.get("id")))
                .findFirst()
                .orElseThrow();
        String evidencia = String.valueOf(regla.get("evidencia"));
        assertThat(evidencia).doesNotContain("usuario_id", "monto", "left(");
        assertThat(evidencia.strip())
                .as("cada fila es un motivo y un conteo, por la funcion que solo cuenta")
                .isEqualTo(
                        """
                        SELECT 'altas_en_espera' AS motivo, altas_en_espera AS cuantas FROM aportes.fn_ops_recorrido_a_medias(:cribado_espera_minutos, :cribado_recorrido_horas)
                        UNION ALL
                        SELECT 'recorrido_sin_terminar', recorrido_sin_terminar FROM aportes.fn_ops_recorrido_a_medias(:cribado_espera_minutos, :cribado_recorrido_horas)""");
        assertThat(String.valueOf(regla.get("evento_notificable")).toLowerCase(java.util.Locale.ROOT))
                .doesNotContain("uif", "umbral", "sospech", "lista", "cribado");
    }

    @Test
    @DisplayName("reserva: la alarma de un negocio frenado no dice de quien ni por que; solo cuenta")
    void laDelNegocioFrenadoNoIdentifica() {
        var regla = ReglasDeAlarma.todas().stream()
                .filter(r -> "ALR-50".equals(r.get("id")))
                .findFirst()
                .orElseThrow();
        assertThat(String.valueOf(regla.get("evidencia")).strip())
                .isEqualTo("SELECT cuantos, desde FROM aportes.fn_ops_coincidencias_por_aclarar()");
        assertThat(List.of(regla.get("responsable_rol"), regla.get("escalamiento_rol")))
                .as("no sale de Cumplimiento")
                .containsExactly("OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER");
        for (String clave : List.of("nombre", "aviso", "al_resolver", "enlace", "evento_notificable", "runbook")) {
            assertThat(String.valueOf(regla.get(clave)).toLowerCase(java.util.Locale.ROOT))
                    .as(clave)
                    .doesNotContain("coincidencia", "lista", "cribado", "uif", "sospech");
        }
    }

    @Test
    @DisplayName("la alarma de cola detenida cubre el outbox de los quince servicios, ni uno menos")
    @SuppressWarnings("unchecked")
    void colaDeLosQuinceServicios() throws IOException {
        Set<String> enLaRegla = new TreeSet<>(
                (List<String>) ((Map<String, Object>) ReglasDeAlarma.CONFIG.get("outbox")).get("esquemas"));
        Set<String> servicios;
        try (Stream<Path> hijos = Files.list(ReglasDeAlarma.RAIZ.resolve("servicios"))) {
            servicios = hijos.filter(Files::isDirectory)
                    .map(p -> p.getFileName().toString().replace('-', '_'))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
        assertThat(enLaRegla).isEqualTo(servicios);
        Set<String> tablas = TablasDelEsquema.leer(ReglasDeAlarma.RAIZ);
        assertThat(enLaRegla.stream().filter(e -> !tablas.contains(e + ".evento_dominio")))
                .as("esquemas sin outbox")
                .isEmpty();
    }

    private static boolean esEsquemaDeServicio(String candidato) {
        return Files.isDirectory(ReglasDeAlarma.RAIZ.resolve("servicios").resolve(candidato.replace('_', '-')));
    }
}
