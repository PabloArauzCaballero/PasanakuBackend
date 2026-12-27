package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El ultimo aviso antes de la mora se decide por el dia en que se rechaza, no por el dia en que se pidio. */
class CU21PagoAutomaticoUltimoAvisoTest extends BaseDePagoAutomatico {

    @Test
    @DisplayName("cuadre · el rechazo llega cuando la gracia ya terminó: se avisa igual")
    void llegaTarde() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        correr();
        debito(o.id(), elPago(o.id()), false);
        enElDia(2);
        correr();

        enElDia(5);
        debito(o.id(), elPago(o.id()), false);

        assertThat(avisos(o.id())).containsExactly("true/true", "true/true");
    }

    @Test
    @DisplayName(
            "cuadre · límite · dos rechazos el último día, uno de un pedido anterior: el último aviso va una sola vez")
    void unaSolaVez() {
        var o = encendida(fixtura.usuario(), -3);
        conGraciaDe(o.id(), 3);
        enElDia(-3);
        correr();
        debito(o.id(), elPago(o.id()), false);
        // El historial lleva la hora de la base: se lo corre al dia en que esta prueba dice que paso.
        dslFixtura.execute(
                """
                DO $$ BEGIN SET LOCAL session_replication_role = replica;
                  UPDATE aportes.historial_estado_pago SET fecha_hora = fecha_hora - interval '3 days'; END $$""");
        enElDia(-1);
        assertThat(correr().pedidas()).isEqualTo(1);

        enElDia(0);
        debito(o.id(), elPago(o.id()), false);
        assertThat(correr().pedidas()).as("queda el intento de hoy").isEqualTo(1);
        debito(o.id(), elPago(o.id()), false);

        assertThat(avisos(o.id())).containsExactly("true/true", "true/true", "true/false");
    }
}
