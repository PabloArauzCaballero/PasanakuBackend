package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-192 · de la operacion a su asiento y vuelta, por HTTP y con el rol real de la base. */
class CU192OperacionTest extends BaseDelLibro {

    @Test
    @DisplayName(
            "Dado un retiro pagado · Cuando contabilidad abre la operación · Entonces ve su movimiento y el asiento enlazado · Y desde ese asiento vuelve a la misma operación")
    void retiro() {
        UUID orden = retiroPedido("120.00");
        enviar(
                persona,
                "/pagos-de-prueba/retiros/" + orden + "/desembolso",
                UUID.randomUUID(),
                "{\"resultado\":\"PAGADO\"}");

        var r = libro("operaciones/RETIRO/" + orden);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("situacion").asText()).isEqualTo("ASENTADA");
        assertThat(r.json().path("movimientos")).hasSize(1);
        var movimiento = r.json().path("movimientos").get(0);
        assertThat(movimiento.path("importe").path("monto").asText()).isEqualTo("120.00");
        assertThat(movimiento.path("importe").path("moneda").asText()).isEqualTo("BOB");
        assertThat(rastros(persona, "LECTURA")).isEqualTo(1);

        var asiento = libro(
                        "asientos/" + r.json().path("asiento").path("asientoId").asText())
                .json();
        assertThat(asiento.path("cuadra").asBoolean()).isTrue();
        assertThat(asiento.path("operacion").path("clase").asText()).isEqualTo("RETIRO");
        assertThat(asiento.path("operacion").path("operacionId").asText()).isEqualTo(orden.toString());
        assertThat(asiento.path("operacion").path("transaccionId").asText())
                .isEqualTo(movimiento.path("transaccionId").asText());
    }

    @Test
    @DisplayName(
            "Dada una compra cuyo asiento llegó después por evento · Cuando contabilidad abre la operación · Entonces ve el asiento aunque el movimiento no lo tenga enlazado")
    void compraPorEvento() {
        UUID compra = UUID.randomUUID();
        UUID transaccion = movimiento("COMPRA_A_ALIADO", "COMPRA_A_ALIADO", compra, "80.00", "BOB", null);
        assertThat(libro("operaciones/COMPRA/" + compra)
                        .json()
                        .path("situacion")
                        .asText())
                .isEqualTo("SIN_ASIENTO");

        UUID asiento = asientoCuadrado("BILLETERA", transaccion, "80.00");

        var r = libro("operaciones/COMPRA/" + compra).json();
        assertThat(r.path("situacion").asText()).isEqualTo("ASENTADA");
        assertThat(r.path("asiento").path("asientoId").asText()).isEqualTo(asiento.toString());
        assertThat(libro("asientos/" + asiento)
                        .json()
                        .path("operacion")
                        .path("operacionId")
                        .asText())
                .isEqualTo(compra.toString());

        // Se devuelve la compra y su contra-asiento tambien llega por evento: el reverso encuentra el suyo.
        movimiento("REVERSO", "AJUSTE", transaccion, "80.00", "BOB", null);
        assertThat(libro("operaciones/COMPRA/" + compra)
                        .json()
                        .path("situacion")
                        .asText())
                .isEqualTo("SIN_ASIENTO");
        UUID contra = asiento("BILLETERA", transaccion, asiento, "", haber("80.00", "BOB"), debe("80.00", "BOB"));
        var devuelta = libro("operaciones/COMPRA/" + compra).json();
        assertThat(devuelta.path("situacion").asText()).isEqualTo("ASENTADA");
        assertThat(devuelta.path("asiento").path("asientoId").asText()).isEqualTo(asiento.toString());
        assertThat(devuelta.path("movimientos")
                        .get(1)
                        .path("asiento")
                        .path("asientoId")
                        .asText())
                .isEqualTo(contra.toString());
    }

    @Test
    @DisplayName(
            "Dada una transferencia anterior a que tuviera asiento · Cuando contabilidad abre la operación · Entonces no figura como una falla")
    void sinRegla() {
        UUID transferencia = UUID.randomUUID();
        UUID transaccion = AntesDeLaRegla.hacer(
                dslFixtura,
                () -> movimiento("TRANSFERENCIA_P2P", "TRANSFERENCIA_P2P", transferencia, "35.00", "BOB", null));
        movimiento("REVERSO", "AJUSTE", transaccion, "35.00", "BOB", null);

        var r = libro("operaciones/TRANSFERENCIA/" + transferencia).json();

        assertThat(r.path("situacion").asText()).isEqualTo("SIN_REGLA_CONTABLE");
        assertThat(r.hasNonNull("asiento")).isFalse();
        // El reverso de algo que no genera asiento tampoco esta en falta: manda el tipo de lo que deshace.
        assertThat(r.path("movimientos")).hasSize(2);
        assertThat(r.path("movimientos").get(1).path("situacion").asText()).isEqualTo("SIN_REGLA_CONTABLE");
    }

    @Test
    @DisplayName(
            "Dada una operación que el libro no conoce · Cuando contabilidad la abre · Entonces responde que no hay movimiento, sin inventar un asiento")
    void desconocida() {
        for (String clase : new String[] {"RECARGA", "RETIRO", "COMPRA", "ENTREGA", "INVERSION", "MOVIMIENTO"}) {
            var r = libro("operaciones/" + clase + "/" + UUID.randomUUID());
            assertThat(r.estado()).as(clase + r.crudo()).isEqualTo(200);
            assertThat(r.json().path("situacion").asText()).isEqualTo("SIN_MOVIMIENTO");
            assertThat(r.json().hasNonNull("asiento")).isFalse();
        }
        // Una consulta que no toca la plata de nadie deja el rastro de quien pregunto.
        assertThat(rastros(operador, "LECTURA")).isEqualTo(6);
    }

    @Test
    @DisplayName(
            "Dada una entrega asentada y otra que no · Cuando se cruzan con el libro · Entonces cada una dice si tiene su asiento")
    void cruceDeEntregas() {
        UUID asentada = UUID.randomUUID();
        UUID faltante = UUID.randomUUID();
        UUID asiento = asientoCuadrado("ENTREGA", asentada, "500.00");

        var r = libro("operaciones/ENTREGA?ids=" + asentada + "&ids=" + faltante);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        var items = r.json().path("items");
        assertThat(items).hasSize(2);
        assertThat(items.get(0).path("operacionId").asText()).isEqualTo(asentada.toString());
        assertThat(items.get(0).path("asiento").path("asientoId").asText()).isEqualTo(asiento.toString());
        assertThat(items.get(1).path("situacion").asText()).isEqualTo("SIN_MOVIMIENTO");
        assertThat(items.get(1).hasNonNull("asiento")).isFalse();
        // El libro no conoce a la persona de una entrega: el rastro lo dice, no finge que el operador se leyo a si
        // mismo.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND justificacion LIKE '%persona afectada no identificada%'
                        """,
                        operador))
                .isEqualTo(1);
        assertThat(libro("asientos/" + asiento)
                        .json()
                        .path("operacion")
                        .path("clase")
                        .asText())
                .isEqualTo("ENTREGA");
    }

    @Test
    @DisplayName("rls · un operador cuyo rol no ve billeteras ajenas deja el rastro de la persona, no el suyo")
    void rastroConRolSinDatos() {
        UUID recarga = UUID.randomUUID();
        movimiento("RECARGA", "ORDEN_RECARGA", recarga, "10.00", "BOB", null);

        var r = pedirComo(
                operador, "OPERADOR", "/contabilidad/operaciones/RECARGA/" + recarga, "CONTABILIDAD_LIBRO_LEER");

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(rastros(persona, "LECTURA")).isEqualTo(1);
        assertThat(rastros(operador, "LECTURA")).isZero();
    }

    @Test
    @DisplayName("rechaza · el libro no se puede escribir con el rol del servicio: es append-only")
    void soloLectura() {
        UUID asiento = asientoCuadrado("AJUSTE", UUID.randomUUID(), "1.00");
        for (String sql : new String[] {
            "UPDATE nucleo_financiero.asiento_contable SET glosa = 'x' WHERE id = ?",
            "DELETE FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?"
        }) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> dslFixtura.transaction(c -> {
                        c.dsl().execute("SET LOCAL ROLE svc_nucleo_financiero");
                        c.dsl().execute(sql, asiento);
                    }))
                    .hasMessageContaining("permission denied");
        }
    }
}
