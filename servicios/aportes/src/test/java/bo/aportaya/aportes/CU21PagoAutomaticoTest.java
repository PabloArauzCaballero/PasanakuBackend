package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El pago automatico cobra una vez, a nombre de la persona, y solo figura pagado con el debito hecho. */
class CU21PagoAutomaticoTest extends BaseDePagoAutomatico {

    @Test
    @DisplayName(
            "cuadre · vence hoy: pide el débito de la cuota completa a nombre de la persona, y queda pagada recién con el débito")
    void pideANombreDeLaPersona() {
        UUID persona = fixtura.usuario();
        var o = encendida(persona, 0);

        assertThat(correr().pedidas()).isEqualTo(1);

        var pedido = pedidoDeDebito(o.id());
        assertThat(pedido.get("persona")).as("no el proceso").isEqualTo(persona.toString());
        assertThat(pedido.get("monto")).isEqualTo("100.00");
        assertThat(pedido.get("canal")).isEqualTo("BILLETERA_MOVIL");
        assertThat(pedido.get("grupo")).isEqualTo("Grupo");
        assertThat(cuota(o.id())).isEqualTo("PENDIENTE");

        debito(o.id(), UUID.fromString(pedido.get("pago", String.class)), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
        assertThat(correr().pedidas()).as("ya pagada").isZero();
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · si la persona lo apaga con la tanda ya empezada, no se cobra; si lo toma otra persona, tampoco")
    void loApaganEnElMedio() {
        UUID persona = fixtura.usuario();
        var apagada = encendida(persona, 0);
        grupos.mientras = () -> fijar(apagada.participanteId(), false, persona);
        var r = correr();
        assertThat(r.pedidas()).isZero();
        assertThat(r.noCorresponde()).isEqualTo(1);
        assertThat(pagos(apagada.id())).isZero();
        assertThat(pedidoDeDebito(apagada.id())).isNull();

        grupos.mientras = () -> fijar(apagada.participanteId(), true, fixtura.usuario());
        fijar(apagada.participanteId(), true, persona);
        assertThat(correr().pedidas()).isZero();
        assertThat(pagos(apagada.id())).isZero();
    }

    @Test
    @DisplayName("concurrencia · apagarlo y cobrar a la vez: o se cobro antes de apagarlo, o no se cobra")
    void apagarYCobrarALaVez() {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            UUID persona = fixtura.usuario();
            var o = encendida(persona, 0);
            var apagar =
                    new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CompletableFuture<Integer>>();
            grupos.mientras = () -> apagar.set(java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                fijar(o.participanteId(), false, persona);
                return pagos(o.id());
            }));
            int pedidas = correr().pedidas();
            // Lo que habia cuando se termino de apagar es lo que queda: despues no aparece ningun cobro.
            assertThat(apagar.get().join()).isEqualTo(pedidas).isEqualTo(pagos(o.id()));
        }
    }

    @Test
    @DisplayName("reintento · no alcanza: no se cobra nada y se avisa; el mismo día no insiste, al día siguiente sí")
    void noAlcanza() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        correr();
        debito(o.id(), elPago(o.id()), false);

        assertThat(cuota(o.id())).isEqualTo("PENDIENTE");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_compensado' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
        correr();
        assertThat(pagos(o.id())).as("un intento por dia").isEqualTo(1);

        enElDia(1);
        assertThat(correr().pedidas()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(2);
        debito(o.id(), elPago(o.id()), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName(
            "Dada una cuota con pago automático, sin saldo y tres días de gracia · Cuando se intenta cada día hasta el último antes de la mora · Entonces se avisa solo el primer fallo y el del último día · Y después de la gracia no se intenta más")
    void avisaElPrimeroYElUltimo() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        for (int dia = 0; dia <= 3; dia++) {
            enElDia(dia);
            assertThat(correr().pedidas()).as("dia " + dia).isEqualTo(1);
            debito(o.id(), elPago(o.id()), false);
        }
        assertThat(avisos(o.id())).containsExactly("true/true", "true/false", "true/false", "true/true");

        enElDia(4);
        assertThat(correr().pedidas()).as("ya corresponde la mora").isZero();
        assertThat(pagos(o.id())).isEqualTo(4);
    }

    @Test
    @DisplayName(
            "reintento · sin gracia hay un solo intento y un solo aviso; el rechazo de un pago a mano se avisa siempre")
    void sinGraciaYAMano() {
        var sola = encendida(fixtura.usuario(), 0);
        conGraciaDe(sola.id(), 0);
        correr();
        debito(sola.id(), elPago(sola.id()), false);
        assertThat(avisos(sola.id())).containsExactly("true/true");
        enElDia(1);
        assertThat(correr().pedidas()).isZero();

        enElDia(0);
        UUID persona = fixtura.usuario();
        var o = encendida(persona, 0);
        conGraciaDe(o.id(), 3);
        correr();
        debito(o.id(), elPago(o.id()), false);
        for (int i = 0; i < 2; i++) {
            pagarAMano(o, persona);
            debito(o.id(), elPago(o.id()), false);
        }
        assertThat(avisos(o.id())).containsExactly("true/true", "false/true", "false/true");
    }

    @Test
    @DisplayName("rechaza · si la persona paga a mano o lo apaga después del primer fallo, no se intenta más")
    void pagoOApago() {
        UUID persona = fixtura.usuario();
        var pagada = encendida(persona, 0);
        var apagada = encendida(fixtura.usuario(), 0);
        conGraciaDe(pagada.id(), 3);
        conGraciaDe(apagada.id(), 3);
        correr();
        debito(pagada.id(), elPago(pagada.id()), false);
        debito(apagada.id(), elPago(apagada.id()), false);

        pagarAMano(pagada, persona);
        debito(pagada.id(), elPago(pagada.id()), true);
        fijar(apagada.participanteId(), false, persona);
        enElDia(1);
        assertThat(correr().pedidas()).isZero();
        assertThat(pagos(pagada.id())).isEqualTo(2);
        assertThat(pagos(apagada.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento · mientras espera el débito, otra corrida no pide otro")
    void enProceso() {
        var o = encendida(fixtura.usuario(), 0);
        correr();
        assertThat(correr().pedidas()).isZero();
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · dos réplicas a la vez: un solo pago y un solo pedido de débito")
    void dosReplicas() throws Exception {
        var o = encendida(fixtura.usuario(), 0);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var una = pool.submit(this::correr);
            var otra = pool.submit(this::correr);
            una.get();
            otra.get();
        }
        assertThat(pagos(o.id())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
    }
}
