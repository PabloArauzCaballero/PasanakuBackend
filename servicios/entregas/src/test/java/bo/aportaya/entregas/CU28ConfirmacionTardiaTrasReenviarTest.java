package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-28 · el proveedor rechaza una orden y DESPUES la confirma como pagada, con la entrega reenviada o sin reenviar.
 *
 * <p>Estas pruebas FOTOGRAFIAN lo que hace hoy el servidor; no dicen que sea lo correcto. La del segundo caso deja a la
 * vista un doble pago que hoy no se impide: la regla que lo cierre es del dueño del producto. Cuando se decida, esas
 * aserciones cambian a proposito. El proveedor es un DOBLE declarado (regla 65, P-14).
 */
class CU28ConfirmacionTardiaTrasReenviarTest extends EscenarioDePagoTardio {

    @Test
    @DisplayName("fuera de orden · la confirmacion tardia llega antes de reenviar: no se emite otra orden y el mayor no"
            + " recibe ningun asiento")
    void confirmacionAntesDeReenviar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c, "tardia-antes");

        pago(vieja.ordenId(), "PAGO-TARDIO-1");

        assertThat(codigoDe(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "tardia-antes-2"), tesoreria))))
                .isEqualTo("AP-CU28-22");
        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(estadoEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(asientos(c)).isEmpty();
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isEqualTo(1);
    }

    @Test
    @DisplayName("fuera de orden · la confirmacion tardia llega despues de reenviar: la orden nueva se acredita igual,"
            + " con un solo asiento, y el primer pago queda solo como incidencia")
    void confirmacionDespuesDeReenviar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c, "tardia-despues");
        SalidaOrden nueva = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "tardia-despues-2"), tesoreria));

        pago(vieja.ordenId(), "PAGO-TARDIO-2");
        pago(nueva.ordenId(), "PAGO-NUEVO-2");

        // El proveedor dice haber pagado DOS veces la misma entrega.
        assertThat(estadoDe(vieja.ordenId())).isEqualTo("RECHAZADA");
        assertThat(estadoDe(nueva.ordenId())).isEqualTo("ACREDITADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.orden_desembolso
                         WHERE entrega_id = ? AND referencia_proveedor IS NOT NULL""",
                        c.entregaId()))
                .isEqualTo(2);
        assertThat(estadoEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(incidencias(c, "ENTREGA_DUPLICADA", "ABIERTA")).isEqualTo(1);
        // El mayor solo recibe el asiento de la orden nueva: la primera salida de plata no esta asentada.
        String monto = valor("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", nueva.ordenId());
        assertThat(acreditados(vieja.ordenId())).isZero();
        assertThat(asientos(c))
                .containsExactly(
                        "DESEMBOLSO_CONFIRMADO debe=0.00 haber=" + monto, "POZO_GRUPO debe=" + monto + " haber=0.00");
    }

    private SalidaOrden rechazada(Caso c, String clave) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        contesta(o.ordenId(), "CUENTA_CERRADA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RECHAZADA");
        return o;
    }

    private int ordenes(Caso c) {
        return contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", c.entregaId());
    }

    /** Las partidas propuestas al mayor por todos los pagos acreditados de la entrega. */
    private List<String> asientos(Caso c) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (p->>'cuenta') || ' debe=' || (p->>'debe') || ' haber=' || (p->>'haber')
                          FROM entregas.evento_dominio e, jsonb_array_elements(e.payload->'asiento'->'partidas') p
                         WHERE e.tipo = 'entregas.desembolso_acreditado' AND e.payload->>'entregaId' = ?
                         ORDER BY 1""",
                        c.entregaId().toString())
                .map(r -> String.valueOf(r.get(0)));
    }
}
