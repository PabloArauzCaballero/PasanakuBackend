package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * E6 · Las reglas de alerta que miran Prometheus y el texto que llega a la campana. Lo comun a todas las reglas lo cuida
 * {@link AlarmasContratoTest}.
 */
class AlarmasPorMetricasContratoTest {

    /** Metricas que consultan las reglas con {@code fuente: prometheus} (E6). Una mal escrita no falla: nunca suena. */
    private static final Set<String> METRICAS_CONOCIDAS = Set.of(
            "http_server_requests_milliseconds_count",
            "aportaya_mensajeria_llamadas_milliseconds_count",
            "aportaya_notificaciones_cola_muerta",
            "process_uptime_milliseconds",
            // E3 (#977), publicidad, y E10, auditoria: cada una la registra su dueño.
            "aportaya_publicidad_compras_trabadas",
            "aportaya_errores_cliente_descartados_total",
            // nucleo-financiero (guarda de asientos, E6) y transparencia (#995, E10).
            "aportaya_mayor_consumo_encendido",
            "aportaya_transparencia_control_del_sello_asientos_sin_sellar",
            "aportaya_transparencia_control_del_sello_ultimo_exito_epoch_segundos",
            // transparencia (control de cadenas, E6) y publicidad (E3, en su -h2).
            "aportaya_transparencia_control_de_cadenas_ultimo_exito_epoch_segundos",
            "aportaya_publicidad_cuenta_de_negocio_sin_destinatario_total",
            // entregas (E5, en su -h11).
            "entregas_titularidad_sin_comprobar_total",
            // identidad (E13).
            "identidad_avisos_sin_superusuario_total",
            // erp (control diario contra el libro, ADR-096).
            "aportaya_erp_libro_control_total",
            "aportaya_erp_libro_control_ultimo_exito_epoch_segundos",
            // conversaciones: cambios de acceso que no se pudieron aplicar ni marcar (ALR-69).
            "aportaya_chat_accesos_sin_marcar_total",
            // plataforma: cada servicio cuenta lo que manda a su cola muerta.
            "aportaya_kafka_cola_muerta_total",
            "aportaya_kafka_cola_muerta_pendientes",
            "aportaya_publicidad_correcciones_sin_confirmar",
            // kyc: documentos sin huella o con la huella de otra clave (ALR-78).
            "aportaya_kyc_huella_sin_comparar_total",
            // notificaciones: la ultima vuelta limpia de los recordatorios de cuota (ALR-87).
            "aportaya_notificaciones_recordatorios_ultimo_exito_epoch_segundos",
            "aportaya_notificaciones_recordatorios_ultimo_rechazo_epoch_segundos",
            // identidad: codigos por WhatsApp que no salieron por total gastado (ALR-88).
            "aportaya_identidad_whatsapp_topes_agotados_total");

    private static final Pattern METRICA =
            Pattern.compile("\\b(?:http|aportaya|entregas|identidad|process|jvm|hikaricp)_[a-z_]+\\b");
    private static final Pattern PARAMETRO = Pattern.compile("(?<![:\\w]):([a-z_]+)\\b");

    private static Map<String, Object> config;

    @BeforeAll
    static void leer() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        config = new Yaml().load(Files.readString(raiz.resolve("despliegue/alertas/reglas.yml")));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> reglas() {
        return (List<Map<String, Object>>) config.get("reglas");
    }

    @Test
    @DisplayName(
            "rechaza: las reglas por metricas usan metricas conocidas y parametros declarados, y no nombran personas")
    void detectoresDePrometheus() {
        Set<String> declarados = ((Map<?, ?>) config.get("parametros"))
                .keySet().stream().map(String::valueOf).collect(Collectors.toSet());
        List<Map<String, Object>> porMetricas = reglas().stream()
                .filter(r -> "prometheus".equals(r.get("fuente")))
                .toList();
        assertThat(porMetricas).hasSize(20);
        List<String> faltas = new ArrayList<>();
        for (Map<String, Object> r : porMetricas) {
            String consulta = r.get("detector") + " " + r.getOrDefault("requiere", "");
            Set<String> metricas =
                    METRICA.matcher(consulta).results().map(m -> m.group()).collect(Collectors.toSet());
            if (metricas.isEmpty() || !METRICAS_CONOCIDAS.containsAll(metricas)) {
                faltas.add(r.get("id") + ": consulta metricas que nadie declaro: " + metricas);
            }
            Matcher p = PARAMETRO.matcher(consulta);
            while (p.find()) {
                if (!declarados.contains(p.group(1))) {
                    faltas.add(r.get("id") + ": parametro :" + p.group(1) + " sin declarar");
                }
            }
            if (consulta.matches("(?s).*((?<!super)usuario|participante|cupo|telefono|(?<!sin_)destinatario).*")) {
                faltas.add(r.get("id") + ": una alarma no se calcula por persona");
            }
        }
        assertThat(faltas).isEmpty();
    }

    @Test
    @DisplayName("toda alarma tiene un aviso legible para quien no es de sistemas y un enlace interno")
    void avisoYEnlace() {
        List<String> faltas = new ArrayList<>();
        for (Map<String, Object> r : reglas()) {
            String aviso = String.valueOf(r.get("aviso"));
            if (aviso.length() < 20 || aviso.length() > 200 || aviso.contains(":errores") || aviso.contains("_")) {
                faltas.add(r.get("id") + ": aviso ausente, largo o con nombres tecnicos");
            }
            if (!String.valueOf(r.get("enlace")).matches("/[a-z][a-z/-]*")) {
                faltas.add(r.get("id") + ": el enlace del aviso no es una ruta interna");
            }
        }
        assertThat(faltas).isEmpty();
    }
}
