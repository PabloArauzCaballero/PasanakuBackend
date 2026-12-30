package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * tanda2-l3l5 H1.S2.M14 · la mitad PRODUCTORA del pacto
 * {@code contratos/pactos/entregas-transparencia-entrega-acreditada.json}: el evento que deja en el outbox la
 * acreditacion REAL de una orden (caso de uso real, PostgreSQL real) se compara contra el MISMO archivo que lee la
 * mitad consumidora ({@code PactoEntregaAcreditadaTest} de transparencia).
 */
class DesembolsoAcreditadoPactoContratoTest extends EscenarioDePagoTardio {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/entregas-transparencia-entrega-acreditada.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    @Test
    @DisplayName("correcto · el evento producido tiene EXACTAMENTE los campos del pacto, y grupoId es el de la entrega")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "pacto-acreditada");

        pago(o.ordenId(), "PAGO-PACTO-1");

        var fila = dslFixtura.fetchOne(
                """
                SELECT tipo, agregado, agregado_id, payload::text AS cuerpo
                  FROM entregas.evento_dominio WHERE tipo = 'entregas.desembolso_acreditado' AND agregado_id = ?""",
                o.ordenId());
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));

        assertThat(fila.get("tipo", String.class)).isEqualTo(pacto.get("tipo").asText());
        assertThat("aportaya." + fila.get("tipo", String.class))
                .isEqualTo(pacto.get("topico").asText());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos")));
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("ejemplo")));
        pacto.get("consumidorExige")
                .forEach(f -> assertThat(cuerpo.hasNonNull(f.asText())).isTrue());
        assertThat(UUID.fromString(cuerpo.get("grupoId").asText()))
                .isEqualTo(dslFixtura.fetchValue(
                        "SELECT grupo_id FROM entregas.entrega_fondo WHERE id = ?", c.entregaId()));
        assertThat(OffsetDateTime.parse(cuerpo.get("acreditadoEn").asText())).isNotNull();
    }

    @Test
    @DisplayName("limite · un pago repetido sobre la misma orden no emite un segundo evento (un sello por entrega)")
    void pagoRepetidoNoEmiteOtro() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "pacto-acreditada-2");

        pago(o.ordenId(), "PAGO-PACTO-2");
        pago(o.ordenId(), "PAGO-PACTO-2");

        assertThat(acreditados(o.ordenId())).isEqualTo(1);
    }

    @Test
    @DisplayName("notificaciones · el evento producido trae todo lo que su pacto exige, con la persona que cobra")
    void productorCumpleElPactoDeAvisos() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = JSON.readTree(Files.readString(
                raiz.resolve("contratos/pactos/entregas-notificaciones-desembolso-acreditado.json"),
                StandardCharsets.UTF_8));
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "pacto-de-avisos");

        pago(o.ordenId(), "PAGO-PACTO-AVISOS");

        JsonNode cuerpo = JSON.readTree((String) dslFixtura
                .fetchOne(
                        """
                        SELECT payload::text FROM entregas.evento_dominio
                         WHERE tipo = 'entregas.desembolso_acreditado' AND agregado_id = ?
                        """,
                        o.ordenId())
                .get(0));
        pacto.get("consumidorExige")
                .forEach(f ->
                        assertThat(cuerpo.hasNonNull(f.asText())).as(f.asText()).isTrue());
    }
}
