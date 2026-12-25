package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 133 · lo que Tesoreria ve de los retiros que esperan, con el rol real de la base. */
class CU11RetirosPendientesTest extends BaseConRolReal {

    /** La lista es de todos: los que dejaron otras pruebas cambiarian el orden y las paginas. */
    @BeforeEach
    void sinRetirosDeOtrasPruebas() {
        dslFixtura.execute("DELETE FROM nucleo_financiero.orden_retiro");
    }

    private Http pendientes(String filtro, String... permisos) {
        return pedirComo(fixtura.usuario(), "TESORERIA", get("/contabilidad/retiros-pendientes" + filtro), permisos);
    }

    private void pedidoHace(UUID orden, int horas) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET solicitada_en = now() - make_interval(hours => ?, mins => 5) WHERE id = ?",
                horas,
                orden);
    }

    @Test
    @DisplayName("cuadre · del que mas espera al mas nuevo, con sus horas y de a paginas; lo terminado no aparece")
    void lista() {
        UUID nuevo = retiroPedido("10.00");
        UUID viejo = retiroPedido("20.00");
        UUID medio = retiroPedido("30.00");
        UUID pagado = retiroPedido("40.00");
        pedidoHace(viejo, 50);
        pedidoHace(medio, 3);
        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = 'PAGADA' WHERE id = ?", pagado);

        var primera = pendientes("?limite=2", "AUDITORIA_LEER");
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(200);
        var filas = primera.json().path("items");
        assertThat(filas).hasSize(2);
        assertThat(filas.get(0).path("ordenId").asText()).isEqualTo(viejo.toString());
        assertThat(filas.get(0).path("horasEsperando").asInt()).isEqualTo(50);
        assertThat(filas.get(0).path("de").asText()).isEqualTo("PERSONA");
        assertThat(filas.get(0).path("estado").asText()).isEqualTo("AUTORIZADA");
        assertThat(filas.get(0).path("neto").path("monto").asText()).isEqualTo("20.00");
        assertThat(filas.get(1).path("ordenId").asText()).isEqualTo(medio.toString());
        assertThat(primera.crudo()).doesNotContain("4321", persona.toString(), billetera.toString());

        var segunda = pendientes(
                "?limite=2&despuesDe=" + primera.json().path("proximoDespuesDe").asText() + "&despuesDeId="
                        + primera.json().path("proximoDespuesDeId").asText(),
                "AUDITORIA_LEER");
        List<String> resto = new ArrayList<>();
        segunda.json().path("items").forEach(f -> resto.add(f.path("ordenId").asText()));
        assertThat(resto).as(segunda.crudo()).containsExactly(nuevo.toString());
        assertThat(segunda.json().path("proximoDespuesDe").asText("null")).isEqualTo("null");
    }

    @Test
    @DisplayName("rls · una persona no la ve, tampoco la de sus propios retiros; medio cursor se rechaza")
    void soloOperadores() {
        retiroPedido("10.00");
        assertThat(pedir(persona, get("/contabilidad/retiros-pendientes")).estado())
                .isEqualTo(403);
        assertThat(pendientes("?despuesDeId=" + UUID.randomUUID(), "AUDITORIA_LEER")
                        .codigo())
                .isEqualTo("AP-CU11-20");
    }
}
