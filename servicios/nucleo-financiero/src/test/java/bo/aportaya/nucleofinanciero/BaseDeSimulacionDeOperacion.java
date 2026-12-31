package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Lo comun de simular recargas y retiros ajenos: pedir la orden, verla, contestarla y mirar que rastro quedo. */
abstract class BaseDeSimulacionDeOperacion extends BaseConRolReal {

    static final String RECARGAS = "RECARGA_ACREDITAR";
    static final String RETIROS = "ENTREGA_EJECUTAR";

    UUID operador;

    /** Las listas son de todos: lo que dejaron otras pruebas cambiaria las paginas. */
    @BeforeEach
    void soloLoDeEstaPrueba() {
        dslFixtura.execute("DELETE FROM nucleo_financiero.orden_retiro");
        // Segun el orden de las clases, otra deja una orden pendiente «cobrada sin acreditar»: ese registro no se borra
        // (R-BIL-42), asi que su orden se cierra y sale de la lista; las demas pendientes se borran.
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE estado = 'PENDIENTE' AND id IN (SELECT orden_recarga_id FROM nucleo_financiero.recarga_sin_acreditar)");
        dslFixtura.execute("DELETE FROM nucleo_financiero.orden_recarga WHERE estado = 'PENDIENTE'");
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        operador = fixtura.usuario();
    }

    UUID recargaPedida(String monto) {
        var r = enviar(
                persona,
                post("/billetera/recargas"),
                UUID.randomUUID(),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"medio":"QR"}"""
                        .formatted(billetera, monto));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("ordenRecargaId").asText());
    }

    /** @param filtros pares nombre y valor. */
    Http recargas(String permiso, String... filtros) {
        return pedirComo(operador, "TESORERIA", con(get("/pagos-de-prueba/operacion/recargas"), filtros), permiso);
    }

    Http retiros(String permiso, String... filtros) {
        return pedirComo(operador, "TESORERIA", con(get("/pagos-de-prueba/operacion/retiros"), filtros), permiso);
    }

    static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder pedido, String... filtros) {
        for (int i = 0; i < filtros.length; i += 2) {
            pedido.param(filtros[i], filtros[i + 1]);
        }
        return pedido;
    }

    Http acreditar(UUID quien, UUID orden, String... permisos) {
        return mandar(quien, post("/pagos-de-prueba/operacion/recargas/{ordenId}/pago", orden), permisos);
    }

    Http rechazarRecarga(UUID quien, UUID orden, String... permisos) {
        return mandar(quien, post("/pagos-de-prueba/operacion/recargas/{ordenId}/rechazo", orden), permisos);
    }

    static String estadoDeLaRecarga(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id = ?", orden)
                .get(0, String.class);
    }

    Http terminar(UUID quien, UUID orden, String resultado, String... permisos) {
        return mandar(
                quien,
                post("/pagos-de-prueba/operacion/retiros/{ordenId}/desembolso", orden)
                        .contentType("application/json")
                        .content("{\"resultado\":\"" + resultado + "\"}"),
                permisos);
    }

    Http mandar(UUID quien, MockHttpServletRequestBuilder pedido, String... permisos) {
        try {
            var r = mvc.perform(pedido.header("Idempotency-Key", UUID.randomUUID())
                            .with(Sesiones.de(quien, "TESORERIA", permisos)))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static List<String> ordenes(Http pagina) {
        List<String> ids = new ArrayList<>();
        assertThat(pagina.estado()).as(pagina.crudo()).isEqualTo(200);
        pagina.json().path("items").forEach(i -> ids.add(i.path("ordenId").asText()));
        return ids;
    }

    static int rastros(UUID consultor, UUID afectado) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int AS n FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        consultor,
                        afectado)
                .get("n", Integer.class);
    }

    /** Lo que quedo en la bitacora de una orden: quien contesto que, y si la persona figura como interesada. */
    List<String> bitacora(UUID orden) {
        return dslFixtura
                .fetch(
                        """
                        SELECT actor_usuario_id, valor_nuevo->>'respuesta' AS respuesta, jsonb_exists(valor_nuevo->'interesados', ?) AS suya
                          FROM comun.bitacora_evento WHERE entidad_id = ? ORDER BY secuencia
                        """,
                        persona.toString(),
                        orden)
                .map(f -> f.get("actor_usuario_id") + " " + f.get("respuesta") + " " + f.get("suya"));
    }

    static String estadoDe(UUID retiro) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", retiro)
                .get(0, String.class);
    }

    static UUID transaccionDe(String tabla, UUID orden) {
        String sql = "orden_retiro".equals(tabla)
                ? "SELECT transaccion_id FROM nucleo_financiero.orden_retiro WHERE id = ?"
                : "SELECT transaccion_id FROM nucleo_financiero.orden_recarga WHERE id = ?";
        return dslFixtura.fetchOne(sql, orden).get(0, UUID.class);
    }

    static List<Http> juntos(Callable<Http> uno, Callable<Http> otro) throws Exception {
        var salida = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var futuros = List.of(uno, otro).stream()
                    .map(c -> hilos.submit(() -> {
                        salida.await();
                        return c.call();
                    }))
                    .toList();
            return List.of(futuros.get(0).get(), futuros.get(1).get());
        }
    }
}
