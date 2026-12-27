package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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

    /** Otras pruebas de esta base suman el mayor de los negocios: la billetera vuelve a ser de la persona. */
    @AfterEach
    void vuelveASerDeLaPersona() {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'USUARIO', socio_comercial_id = NULL, usuario_id = ? WHERE id = ? AND tipo = 'SOCIO_COMERCIAL'",
                persona,
                billetera);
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
        assertThat(filas.get(0).path("liberacion").asText()).isEqualTo("NO_HACE_FALTA");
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

    /** Con su {@code sesion_id}: una firma sin sesion no vale. */
    private Http firmar(MockHttpServletRequestBuilder ruta, UUID quien, UUID orden, String... permisos)
            throws Exception {
        var r = mvc.perform(ruta.with(Sesiones.enSesion(quien, UUID.randomUUID(), "TESORERIA", permisos))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ordenIds\":[\"%s\"],\"declaroNoTenerParte\":true}".formatted(orden)))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString());
    }

    @Test
    @DisplayName(
            "rls · dos personas de Tesoreria liberan el de un negocio; sin permiso, 403; el de una persona no se libera")
    void liberar() throws Exception {
        UUID orden = retiroPedido("10.00");
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID socio = UUID.randomUUID();
        String proponer = "/contabilidad/retiros-pendientes/liberaciones";
        assertThat(firmar(post(proponer), ana, orden, "AUDITORIA_LEER").estado())
                .isEqualTo(403);
        assertThat(firmar(post(proponer + "/autorizacion"), ana, orden, "AUDITORIA_LEER")
                        .estado())
                .isEqualTo(403);
        assertThat(firmar(post(proponer), ana, orden, "TESORERIA_OPERAR").codigo())
                .isEqualTo("AP-CU11-23");

        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'SOCIO_COMERCIAL', socio_comercial_id = ?, usuario_id = NULL WHERE id = ?",
                socio,
                billetera);
        var lista = pendientes("", "AUDITORIA_LEER");
        assertThat(lista.json().at("/items/0/liberacion").asText()).isEqualTo("FALTA_PROPONER");

        String titular = "/contabilidad/retiros-pendientes/" + orden + "/titular";
        assertThat(pedirComo(
                                ana,
                                "TESORERIA",
                                get("/contabilidad/retiros-pendientes/" + orden + "/titular"),
                                "AUDITORIA_LEER")
                        .estado())
                .isEqualTo(org.springframework.http.HttpStatus.FORBIDDEN.value());
        assertThat(lecturasDe(orden)).as("el rechazado no leyo nada").isZero();
        var visto = pedirComo(ana, "TESORERIA", get(titular), "TESORERIA_OPERAR");
        assertThat(visto.estado()).as(visto.crudo()).isEqualTo(200);
        String nombre = visto.json().path("titular").asText();
        assertThat(nombre).isNotBlank();
        assertThat(lista.crudo()).as("la lista general no lleva nombres").doesNotContain(nombre);
        assertThat(lecturasDe(orden)).isOne();
        // La cuenta de destino de un negocio nace sin usuario (CuentaDelNegocioRepositorio).
        dslFixtura.execute(
                "UPDATE nucleo_financiero.instrumento_fondeo SET usuario_id = NULL, socio_comercial_id = ? WHERE id = (SELECT instrumento_destino_id FROM nucleo_financiero.orden_retiro WHERE id = ?)",
                socio,
                orden);
        var detalle = pedirComo(ana, "AUDITOR", get("/billetera/retiros/" + orden), "AUDITORIA_LEER");
        assertThat(detalle.estado()).as(detalle.crudo()).isEqualTo(200);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE socio_afectado_id = ? AND usuario_afectado_id IS NULL",
                                socio)
                        .get(0, Integer.class))
                .as("el titular y el detalle dejan rastro con el negocio, no con una persona")
                .isEqualTo(2);
        assertThat(firmar(post(proponer), ana, orden, "TESORERIA_OPERAR").codigo())
                .as("publicidad no contesta: nadie firma")
                .isEqualTo("AP-CU11-26");
        for (UUID quien : new UUID[] {ana, beto}) {
            otros.contesta(
                    "/socios/interno/" + socio + "/vinculos/" + quien,
                    200,
                    "{\"socioId\":\"%s\",\"usuarioId\":\"%s\",\"vinculado\":false}".formatted(socio, quien));
        }
        var primera = firmar(post(proponer), ana, orden, "TESORERIA_OPERAR");
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(200);
        assertThat(primera.json().path("firmados").asInt()).isOne();
        assertThat(firmar(post(proponer + "/autorizacion"), ana, orden, "TESORERIA_OPERAR")
                        .codigo())
                .isEqualTo("AP-CU11-24");
        assertThat(firmar(post(proponer + "/autorizacion"), beto, orden, "TESORERIA_OPERAR")
                        .json()
                        .path("firmados")
                        .asInt())
                .isOne();
        assertThat(pendientes("", "AUDITORIA_LEER")
                        .json()
                        .at("/items/0/liberacion")
                        .asText())
                .isEqualTo("LIBERADA");
        assertThat(pedirComo(ana, "TESORERIA", get(titular), "TESORERIA_OPERAR").codigo())
                .as("ya no espera firma: no se muestra")
                .isEqualTo("AP-CU11-16");
    }

    private int lecturasDe(UUID orden) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE justificacion LIKE ?",
                        "Liberacion del retiro " + orden + "%")
                .get(0, Integer.class);
    }
}
