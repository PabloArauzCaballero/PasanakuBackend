package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * H13.S1.M5 · Las reglas de alerta son verificables: cada una apunta a un responsable que existe en el catalogo de roles, a un
 * procedimiento completo, y a un aviso con la forma que {@code notificaciones} acepta. Cuales son lo fija
 * {@link AlarmasEsperadasContratoTest}, y que leen, {@link AlarmasDetectoresContratoTest}.
 *
 * <p>Fija la FORMA del aviso, sin el servicio corriendo (regla 65). Que cada alarma SUENE se prueba con incidentes
 * inyectados en {@code despliegue/ensayos/alarmas/ensayo_alarmas.sh}.
 */
class AlarmasContratoTest {

    private static final List<String> SECCIONES =
            List.of("sintomas", "diagnostico", "acciones seguras", "recuperacion", "validacion", "escalamiento");
    private static final Set<Object> CUMPLIMIENTO = Set.of("OFICIAL_CUMPLIMIENTO", "COMPLIANCE_MANAGER");
    private static final Set<String> SEVERIDADES = Set.of("CRITICA", "ALTA", "NORMAL");

    @Test
    @DisplayName("rechaza: umbrales sin fuente no se declaran aptos para produccion (regla 97.5.4)")
    void losUmbralesSinteticosNoSonDeProduccion() {
        assertThat(ReglasDeAlarma.CONFIG.get("apto_produccion"))
                .as("mientras los umbrales sean sinteticos, apto_produccion debe ser false")
                .isEqualTo(false);
    }

    @Test
    @DisplayName("cada regla tiene severidad valida y responsable y escalamiento distintos, del catalogo de roles")
    void responsablesDelCatalogo() throws IOException {
        Set<String> roles = rolesSembrados();
        List<String> faltas = new ArrayList<>();
        for (Map<String, Object> r : ReglasDeAlarma.todas()) {
            String id = (String) r.get("id");
            if (!SEVERIDADES.contains(r.get("severidad"))) {
                faltas.add(id + ": severidad invalida");
            }
            for (String clave : List.of("responsable_rol", "escalamiento_rol")) {
                if (!roles.contains((String) r.get(clave))) {
                    faltas.add(id + ": " + clave + " «" + r.get(clave) + "» no es un rol sembrado");
                }
            }
            if (r.get("responsable_rol").equals(r.get("escalamiento_rol"))) {
                faltas.add(id + ": escalar al mismo rol no escala");
            }
            if (!Boolean.valueOf(CUMPLIMIENTO.contains(r.get("responsable_rol")))
                    .equals(r.get("reservada"))) {
                faltas.add(id + ": sin `reservada` bien puesta el evaluador la calla (true: Cumplimiento)");
            }
            if (!String.valueOf(r.get("evento_notificable")).matches("[A-Z][A-Z_]{4,39}")) {
                faltas.add(id + ": evento_notificable con forma invalida (tipo de evento_notificable: 40 maximo)");
            }
        }
        assertThat(faltas).isEmpty();
    }

    @Test
    @DisplayName("rechaza: todo procedimiento existe y tiene las seis secciones del runbook")
    void procedimientoCompleto() throws IOException {
        List<String> faltas = new ArrayList<>();
        for (Map<String, Object> r : ReglasDeAlarma.todas()) {
            Path runbook = ReglasDeAlarma.RAIZ.resolve((String) r.get("runbook"));
            if (!Files.isRegularFile(runbook)) {
                faltas.add(r.get("id") + ": no existe " + runbook);
                continue;
            }
            String texto = sinAcentos(Files.readString(runbook)).toLowerCase(java.util.Locale.ROOT);
            for (String seccion : SECCIONES) {
                if (!texto.contains("## " + seccion)) {
                    faltas.add(r.get("id") + ": al runbook le falta «## " + seccion + "»");
                }
            }
            if (!texto.contains(String.valueOf(r.get("id")).toLowerCase(java.util.Locale.ROOT))) {
                faltas.add(r.get("id") + ": el runbook no nombra a su alarma");
            }
        }
        assertThat(faltas).isEmpty();
    }

    @Test
    @DisplayName("el aviso tiene la forma que notificaciones acepta: destinatarioId, evento y datos, y nada mas")
    @SuppressWarnings("unchecked")
    void formaDelAviso() throws IOException {
        Map<String, Object> contrato = new Yaml()
                .load(Files.readString(ReglasDeAlarma.RAIZ.resolve(
                        "servicios/notificaciones/src/main/resources/openapi/notificaciones.yaml")));
        Map<String, Object> esquemas =
                (Map<String, Object>) ((Map<String, Object>) contrato.get("components")).get("schemas");
        Map<String, Object> entrada = (Map<String, Object>) esquemas.get("EntradaNotificacion");

        assertThat((List<String>) entrada.get("required"))
                .as("el evaluador de alarmas arma exactamente esto (despliegue/alertas/evaluar_alarmas.py)")
                .containsExactlyInAnyOrder("destinatarioId", "evento", "datos");
        assertThat(entrada.get("additionalProperties")).isEqualTo(false);
    }

    private Set<String> rolesSembrados() throws IOException {
        Map<String, Object> semilla = new Yaml()
                .load(Files.readString(ReglasDeAlarma.RAIZ.resolve("infra/seeders/minimos/10-roles-y-permisos.json")));
        Set<String> roles = new HashSet<>();
        for (Object bloque : (List<?>) semilla.get("bloques")) {
            Map<?, ?> b = (Map<?, ?>) bloque;
            if ("rol".equals(b.get("tabla"))) {
                for (Object fila : (List<?>) b.get("filas")) {
                    roles.add(String.valueOf(((Map<?, ?>) fila).get("codigo")));
                }
            }
        }
        return roles;
    }

    private static String sinAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
