package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.aplicacion.CompletarTurnosEntregados;
import bo.aportaya.entregas.infraestructura.TurnosEntregadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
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
 * La mitad PRODUCTORA del pacto {@code contratos/pactos/entregas-grupos-turno-entregado.json}: lo que deja en el outbox la
 * acreditacion REAL de una orden, y el completado de lo ya pasado, contra el MISMO archivo que lee la mitad consumidora
 * ({@code ConsumidorDeTurnosEntregadosKafkaTest} de grupos).
 */
class TurnoEntregadoPactoContratoTest extends EscenarioDePagoTardio {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/entregas-grupos-turno-entregado.json";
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

    private static int avisos(UUID entrega) {
        return ((Number) dslFixtura.fetchValue(
                        "SELECT count(*) FROM entregas.evento_dominio WHERE tipo = 'entregas.turno_entregado' AND agregado_id = ?",
                        entrega))
                .intValue();
    }

    @Test
    @DisplayName(
            "correcto · acreditar emite UN aviso con los campos del pacto y el turno, el período y el grupo de la entrega")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "pacto-turno-1");

        pago(o.ordenId(), "PAGO-TURNO-1");
        pago(o.ordenId(), "PAGO-TURNO-1");

        assertThat(avisos(c.entregaId())).isEqualTo(1);
        var fila = dslFixtura.fetchOne(
                """
                SELECT agregado, payload::text AS cuerpo FROM entregas.evento_dominio
                 WHERE tipo = 'entregas.turno_entregado' AND agregado_id = ?""",
                c.entregaId());
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));
        assertThat("aportaya.entregas.turno_entregado")
                .isEqualTo(pacto.get("topico").asText());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos"))).isEqualTo(claves(pacto.get("ejemplo")));
        var entrega = dslFixtura.fetchOne(
                "SELECT grupo_id, periodo_id, turno_id FROM entregas.entrega_fondo WHERE id = ?", c.entregaId());
        assertThat(cuerpo.get("grupoId").asText())
                .isEqualTo(entrega.get("grupo_id").toString());
        assertThat(cuerpo.get("periodoId").asText())
                .isEqualTo(entrega.get("periodo_id").toString());
        assertThat(cuerpo.get("turnoId").asText())
                .isEqualTo(entrega.get("turno_id").toString());
        assertThat(OffsetDateTime.parse(cuerpo.get("entregadoEn").asText())).isNotNull();
    }

    @Test
    @DisplayName(
            "limite · completar lo ya pasado avisa una vez por entrega hecha y nunca por una sin hacer; el mayor no recibe nada nuevo")
    void completaLoYaPasado() {
        Caso hecha = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(hecha, "pacto-turno-2");
        pago(o.ordenId(), "PAGO-TURNO-2");
        Caso sinHacer = caso(true, true);
        // Como quedo antes de que existiera el aviso.
        dslFixtura.execute(
                "DELETE FROM entregas.evento_dominio WHERE tipo = 'entregas.turno_entregado' AND agregado_id = ?",
                hecha.entregaId());
        var completar = new CompletarTurnosEntregados(
                new Datos(dsl), new TurnosEntregadosRepositorio(), new Outbox("entregas"), Reloj.delSistema());

        while (vuelta(completar) > 0) {
            // de a una por vuelta: tambien se prueba que avanza
        }

        assertThat(avisos(hecha.entregaId())).isEqualTo(1);
        assertThat(avisos(sinHacer.entregaId())).isZero();
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
        assertThat(vuelta(completar)).isZero();
    }

    private static int vuelta(CompletarTurnosEntregados completar) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return completar.completar(1, new Traza(UUID.randomUUID().toString()));
        });
    }
}
