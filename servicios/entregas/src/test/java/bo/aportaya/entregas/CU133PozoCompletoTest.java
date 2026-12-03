package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H8.S1.M2/M4/M6 · El pozo completo, una sola vez, contra PostgreSQL real.
 *
 * <p>aportes va como DOBLE de tres niveles (regla 65): lo que queda verificado es la orquestacion de
 * este servicio y su persistencia, no el servicio vecino. El respaldo empresarial se retiro (F2.L2.M01):
 * el faltante queda pendiente hasta la cobertura con el fondo del grupo (F3.L2.M05). Los limites y los
 * invalidos (aportes caido, periodo ajeno, restricciones de la base) estan en
 * {@link CU133PozoCompletoRechazosTest}, separada por la regla de tamano de archivo.
 */
class CU133PozoCompletoTest extends BaseDePozoCompleto {

    @Test
    @DisplayName(
            "CORRECTO · Dado un pozo con todos los aportes confirmados · Cuando se fondea · Entonces nace la entrega PROGRAMADA con bruto = neto = Bs 6.000 y no se le pide nada a garantia")
    void pozoCompletoSinFaltante() {
        var c = caso();
        aportesConfirma(c, "6000.00");

        var salida = fondear(c, "fondeo-1-" + c.e().turnoId());

        assertThat(salida.estadoDelFondeo()).isEqualTo("FONDEADO");
        assertThat(salida.cifras().pendiente()).isEqualTo(bob("0.00"));
        var fila = dsl.fetchOne(
                "SELECT estado, monto_bolsa_bruto, total_deducciones, monto_neto_a_entregar FROM entregas.entrega_fondo WHERE id = ?",
                salida.entregaId());
        assertThat(fila.get(0, String.class)).isEqualTo("PROGRAMADA");
        assertThat(fila.get(1, BigDecimal.class)).isEqualByComparingTo("6000.00");
        assertThat(fila.get(2, BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(fila.get(3, BigDecimal.class)).isEqualByComparingTo("6000.00");
    }

    @Test
    @DisplayName(
            "CORRECTO · Dado pozo Bs 6.000 y Bs 5.000 confirmados · Cuando se fondea · Entonces la empresa no cubre nada: los Bs 1.000 quedan pendientes, el principal sigue COMPLETO y el fondeo cuadra en la base")
    void ejemploDelPlan() {
        var c = caso();
        aportesConfirma(c, "5000.00");

        var salida = fondear(c, "fondeo-2-" + c.e().turnoId());

        assertThat(salida.estadoDelFondeo()).isEqualTo("CON_PENDIENTE");
        assertThat(salida.cifras().cubiertoEmpresa()).isEqualTo(bob("0.00"));
        // Cuadre desde la fuente: pozo = confirmado + mutual + faltante; faltante = empresa (cero) + pendiente.
        var f = dsl.fetchOne(
                """
                SELECT monto_pozo, monto_confirmado, monto_cubierto_mutual, monto_faltante,
                       monto_cubierto_empresa, monto_pendiente, estado, cobertura_respaldo_id
                  FROM entregas.fondeo_entrega WHERE turno_id = ?
                """,
                c.e().turnoId());
        assertThat(f.get(0, BigDecimal.class))
                .isEqualByComparingTo(f.get(1, BigDecimal.class)
                        .add(f.get(2, BigDecimal.class))
                        .add(f.get(3, BigDecimal.class)));
        assertThat(f.get(3, BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(f.get(4, BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(f.get(5, BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(f.get(6, String.class)).isEqualTo("CON_PENDIENTE");
        assertThat(f.get(7, UUID.class)).isNull();
        assertThat(numero("SELECT monto_bolsa_bruto FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId()))
                .isEqualByComparingTo("6000.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.evento_dominio WHERE tipo = 'entregas.pozo_con_faltante' AND agregado_id = ?",
                        salida.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un pozo fondeado y autorizado · Cuando se vuelve a fondear el mismo turno · Entonces no nace otra entrega y el principal sigue siendo Bs 6.000")
    void seEntregaUnaSolaVez() {
        var c = caso();
        aportesConfirma(c, "6000.00");
        var salida = fondear(c, "fondeo-3-" + c.e().turnoId());

        transaccion.execute(t -> entregaCU.autorizar(salida.entregaId(), null, deOperador()));

        // El cierre manual con un monto libre se retiro (F1.L2.M08): la entrega solo queda ENTREGADA al acreditarse su
        // desembolso (CU-28). Volver a fondear el turno no abre otra entrega ni cambia el principal.
        var otraVez = fondear(c, "fondeo-3-" + c.e().turnoId());
        assertThat(otraVez.entregaId()).isEqualTo(salida.entregaId());
        assertThat(otraVez.esNuevo()).isFalse();
        assertThat(entregasDelTurno(c)).isEqualTo(1);
        assertThat(numero("SELECT monto_neto_a_entregar FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId()))
                .isEqualByComparingTo("6000.00");
    }

    @Test
    @DisplayName(
            "Dada la misma clave dos veces con faltante · Cuando se fondea · Entonces hay una entrega, un fondeo y una sola incidencia (idempotencia)")
    void idempotente() {
        var c = caso();
        aportesConfirma(c, "5000.00");

        var primera = fondear(c, "fondeo-4-" + c.e().turnoId());
        var segunda = fondear(c, "fondeo-4-" + c.e().turnoId());

        assertThat(segunda.entregaId()).isEqualTo(primera.entregaId());
        assertThat(segunda.fondeoId()).isEqualTo(primera.fondeoId());
        assertThat(segunda.esNuevo()).isFalse();
        assertThat(entregasDelTurno(c)).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM entregas.fondeo_entrega WHERE turno_id = ?", c.e().turnoId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = 'FONDO_INCOMPLETO'",
                        primera.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un faltante de Bs 1.000 sin quien lo cubra · Cuando se fondea · Entonces la entrega queda BLOQUEADA con el pozo completo, la deuda de Bs 1.000 conservada y una incidencia CRITICA abierta; autorizarla se rechaza")
    void faltaExtraordinariaDeCaja() {
        var c = caso();
        aportesConfirma(c, "5000.00");

        var salida = fondear(c, "fondeo-5-" + c.e().turnoId());
        // reintento sin cambios: no duplica incidencia ni entrega
        fondear(c, "fondeo-5-" + c.e().turnoId());

        assertThat(salida.estadoDelFondeo()).isEqualTo("CON_PENDIENTE");
        assertThat(salida.cifras().pendiente()).isEqualTo(bob("1000.00"));
        assertThat(dsl.fetchOne("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId())
                        .get(0, String.class))
                .isEqualTo("BLOQUEADA_POR_FONDO_INCOMPLETO");
        assertThat(numero("SELECT monto_bolsa_bruto FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId()))
                .isEqualByComparingTo("6000.00");
        var inc = dsl.fetchOne(
                "SELECT count(*)::int, min(severidad), min(estado) FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = 'FONDO_INCOMPLETO'",
                salida.entregaId());
        assertThat(inc.get(0, Integer.class)).isEqualTo(1);
        assertThat(inc.get(1, String.class)).isEqualTo("CRITICA");
        assertThat(inc.get(2, String.class)).isEqualTo("ABIERTA");
        assertThatThrownBy(() -> transaccion.execute(t -> entregaCU.autorizar(salida.entregaId(), null, deOperador())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-03"));
    }

    @Test
    @DisplayName(
            "Dado que los aportes tardios completan el pozo · Cuando se pide el REFONDEO de la entrega (R4-17: repetir el pedido ya no escribe) · Entonces se completa el mismo fondeo, la entrega se destraba y la incidencia queda RESUELTA")
    void aportesTardiosYReintento() {
        var c = caso();
        aportesConfirma(c, "5000.00");
        var bloqueada = fondear(c, "fondeo-6-" + c.e().turnoId());

        aportesConfirma(c, "6000.00"); // llegaron los aportes que faltaban
        var repetida = fondear(c, "fondeo-6-" + c.e().turnoId());
        assertThat(repetida.estadoDelFondeo())
                .as("repetir el pedido no completa nada (R4-17)")
                .isEqualTo("CON_PENDIENTE");
        var completada =
                pozoCU.refondear(bloqueada.entregaId(), UUID.randomUUID().toString(), c.ctx());

        assertThat(completada.entregaId()).isEqualTo(bloqueada.entregaId());
        assertThat(completada.fondeoId()).isEqualTo(bloqueada.fondeoId());
        assertThat(completada.estadoDelFondeo()).isEqualTo("FONDEADO");
        assertThat(dsl.fetchOne("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", completada.entregaId())
                        .get(0, String.class))
                .isEqualTo("PROGRAMADA");
        assertThat(dsl.fetchOne(
                                "SELECT estado FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = 'FONDO_INCOMPLETO'",
                                completada.entregaId())
                        .get(0, String.class))
                .isEqualTo("RESUELTA");
        assertThat(entregasDelTurno(c)).isEqualTo(1);
        // y ahora si sale, una sola vez
        transaccion.execute(t -> entregaCU.autorizar(completada.entregaId(), null, deOperador()));
        assertThat(contar("SELECT count(*)::int FROM entregas.fondeo_entrega WHERE turno_id = ?", c.e().turnoId()))
                .isEqualTo(1);
    }
}
