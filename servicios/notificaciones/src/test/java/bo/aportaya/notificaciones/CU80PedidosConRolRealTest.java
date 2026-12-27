package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.ConsultarSupresion;
import bo.aportaya.notificaciones.aplicacion.SolicitarAviso;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que otros le piden a notificaciones por HTTP (CU-80), con el rol real del servicio (ADR-093). */
class CU80PedidosConRolRealTest extends BaseDeNotificaciones {

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM notificaciones.lista_supresion WHERE identificador LIKE 'pedido-%'");
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "Dado un pedido de aviso de soporte · Cuando se registra · Entonces queda un solo evento para el despacho")
    void elPedidoQuedaEnElOutbox() {
        var solicitar = new SolicitarAviso(new Datos(dsl), new Outbox("notificaciones"));
        UUID destinatario = fixtura.usuario();

        var salida = transaccion.execute(e -> solicitar.ejecutar(
                new SolicitarAviso.Entrada(destinatario, "APORTE_ACREDITADO", Map.of("n", "1")),
                operador(fixtura.usuario())));

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.evento_dominio WHERE agregado_id = ? AND payload->>'destinatarioId' = ?",
                        salida.notificacionId(),
                        destinatario.toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado alguien que pidió no recibir una categoría · Cuando quien administra un grupo consulta · Entonces se le dice que sí"
                    + " para esa y que no para otra")
    void laBajaSeVeSinSerElTitular() {
        String correo = darDeBaja("COMERCIAL");
        var consulta = new ConsultarSupresion(new Datos(dsl), new SupresionRepositorio());
        var organizador = contextoDe(fixtura.usuario());

        Boolean comercial = transaccion.execute(e -> consulta.estaSuprimido(correo, "COMERCIAL", organizador));
        Boolean transaccional = transaccion.execute(e -> consulta.estaSuprimido(correo, "TRANSACCIONAL", organizador));

        assertThat(comercial).isTrue();
        assertThat(transaccional).isFalse();
    }

    @Test
    @DisplayName(
            "Dado alguien que pidió no recibir nada · Cuando quien administra un grupo consulta por cualquier categoría · Entonces"
                    + " se le dice que sí")
    void laBajaDeTodasValeParaCualquierCategoria() {
        String correo = darDeBaja("TODAS");
        var consulta = new ConsultarSupresion(new Datos(dsl), new SupresionRepositorio());
        var organizador = contextoDe(fixtura.usuario());

        for (String categoria : List.of("COMERCIAL", "TRANSACCIONAL", "COBRANZA")) {
            Boolean suprimido = transaccion.execute(e -> consulta.estaSuprimido(correo, categoria, organizador));
            assertThat(suprimido).as(categoria).isTrue();
        }
        Boolean otra = transaccion.execute(e -> consulta.estaSuprimido("otra-" + correo, "COMERCIAL", organizador));
        assertThat(otra).isFalse();
    }

    @Test
    @DisplayName("rechaza · la baja de un telefono, guardada con SMS o WHATSAPP, vale aunque el canal este apagado")
    void laBajaDeUnTelefono() {
        var consulta = new ConsultarSupresion(new Datos(dsl), new SupresionRepositorio());
        var organizador = contextoDe(fixtura.usuario());

        for (String canal : List.of("SMS", "WHATSAPP")) {
            String telefono = "+5910" + UUID.randomUUID().toString().substring(0, 8);
            darDeBaja(telefono, canal, "TODAS");
            Boolean suprimido =
                    transaccion.execute(e -> consulta.estaSuprimido(telefono, "INVITACION_GRUPO", organizador));
            Boolean otro =
                    transaccion.execute(e -> consulta.estaSuprimido(telefono + "0", "INVITACION_GRUPO", organizador));
            assertThat(suprimido).as(canal).isTrue();
            assertThat(otro).as(canal).isFalse();
        }
    }

    private static String darDeBaja(String categoria) {
        String correo = "pedido-" + UUID.randomUUID() + "@ejemplo.invalid";
        darDeBaja(correo, "CORREO", categoria);
        return correo;
    }

    private static void darDeBaja(String identificador, String canal, String categoria) {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.lista_supresion
                    (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                VALUES (gen_random_uuid(), ?, ?, 'QUEJA_SPAM', ?, true, now(), false)
                """,
                identificador,
                canal,
                categoria);
    }
}
