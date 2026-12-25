package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica.Resultado;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Un oyente que se enciende por primera vez lee tambien los avisos viejos. El de un periodo que una persona ya entrego a
 * mano nunca quedo marcado: aca se comprueba que atenderlo NO paga otra vez.
 */
class IdempotenciaPersistidaDelAvisoViejoTest extends BaseDeSagaAutomatica {

    /** Una persona fondea, autoriza y ordena el pago: el camino manual, sin la saga. Devuelve la orden. */
    private UUID ordenadaAMano(Caso c) {
        aportesConfirma(c, "6000.00");
        var fondeo = fondear(c, "fondeo-" + c.e().turnoId());
        UUID cuenta = cuentaDelBeneficiario(c, true);
        transaccion.execute(t -> entregaCU.autorizar(fondeo.entregaId(), null, deOperador()));
        return transaccion
                .execute(t -> desembolsoCU.emitir(
                        new EntradaOrden(
                                fondeo.entregaId(),
                                fixtura.proveedor(),
                                cuenta,
                                "Entrega manual",
                                "des-" + c.e().turnoId(),
                                false,
                                null),
                        deOperador()))
                .ordenId();
    }

    @Test
    @DisplayName("aviso viejo de un periodo ya ENTREGADO a mano: ni otra orden ni otro pago")
    void yaEntregado() {
        var c = conTurno();
        UUID orden = ordenadaAMano(c);
        transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(
                        orden, OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1), true, "REF-" + orden, null, "OK"),
                c.ctx()));
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ORDENADA);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(ordenDe(c)).isEqualTo(orden);
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(eventos("entregas.desembolso_ordenado", orden)).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_acreditado", orden)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
    }

    @Test
    @DisplayName("aviso viejo con la orden manual todavia en camino: se respeta esa orden y no nace otra")
    void conOrdenEnCamino() {
        var c = conTurno();
        UUID orden = ordenadaAMano(c);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(Resultado.ORDENADA);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(ordenDe(c)).isEqualTo(orden);
        assertThat(eventos("entregas.desembolso_ordenado", orden)).isEqualTo(1);
    }
}
