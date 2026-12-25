package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.dominio.AsientoDeEntrega;
import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo;
import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo.Linea;
import bo.aportaya.entregas.infraestructura.DeduccionRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D23 · la entrega solo deduce la deuda PROPIA del beneficiario cubierta por el fondo de garantia, una linea por deuda y sin
 * superar la bolsa, contra PostgreSQL real. {@code garantia} va como DOBLE de tres niveles (regla 65): correcto, limite e
 * invalido (no responde). Lo que queda verificado es la orquestacion de este servicio y su persistencia, no el servicio vecino.
 */
class CU22DeduccionDeLaEntregaTest extends BaseDePozoCompleto {

    private Optional<List<Linea>> respuesta = Optional.of(List.of());

    private final DeudaCubiertaPorElFondo garantia = cupo -> respuesta;

    private CU22EntregarPozoCompleto cu() {
        return new CU22EntregarPozoCompleto(aportesDoble, registroDelFondeo, garantia, titularesDoble);
    }

    private static Linea deuda(String monto) {
        return new Linea(UUID.randomUUID(), bob(monto));
    }

    @Test
    @DisplayName(
            "cuadre: dos deudas cubiertas por el fondo (100.00 y 25.50) bajan el neto de 6000.00 a 5874.50, una linea cada una, y el asiento cuadra con la reserva del fondo")
    void dosDeudas() {
        var c = caso();
        aportesConfirma(c, "6000.00");
        respuesta = Optional.of(List.of(deuda("100.00"), deuda("25.50")));

        var salida = cu().fondear(pedido(c, "fondeo-d1-" + c.e().turnoId()), c.ctx());

        var fila = dslFixtura.fetchOne(
                "SELECT monto_bolsa_bruto, total_deducciones, monto_neto_a_entregar FROM entregas.entrega_fondo WHERE id = ?",
                salida.entregaId());
        assertThat(fila.get(0, BigDecimal.class)).isEqualByComparingTo("6000.00");
        assertThat(fila.get(1, BigDecimal.class)).isEqualByComparingTo("125.50");
        assertThat(fila.get(2, BigDecimal.class)).isEqualByComparingTo("5874.50");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.deduccion_entrega WHERE entrega_id = ? AND tipo = 'REPOSICION_FONDO_GARANTIA'",
                        salida.entregaId()))
                .isEqualTo(2);

        // El asiento que se propone explica cada linea y vuelve al fondo: D pozo = H desembolso + H reserva (x2).
        var deducciones = new EntregaRepositorio().deduccionesVigentes(dsl, salida.entregaId(), Moneda.BOB);
        var partidas = new AsientoDeEntrega(salida.entregaId(), bob("5874.50"), deducciones).partidas();
        assertThat(partidas)
                .extracting(AsientoDeEntrega.Partida::cuenta)
                .containsExactly("POZO_GRUPO", "DESEMBOLSO_CONFIRMADO", "FONDO_DE_GARANTIA", "FONDO_DE_GARANTIA");
        var debe = partidas.stream().map(p -> p.debe().monto()).reduce(BigDecimal.ZERO, BigDecimal::add);
        var haber = partidas.stream().map(p -> p.haber().monto()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(debe).isEqualByComparingTo("6000.00").isEqualByComparingTo(haber);
        System.out.println("ENTREGA | bruto=6000.00 deducciones=125.50 (2 lineas) neto=5874.50 | asiento D pozo=" + debe
                + " = H desembolso 5874.50 + H reserva del fondo 125.50 | haber=" + haber);
    }

    @Test
    @DisplayName(
            "cuadre: limite, una deuda mayor que la bolsa se recorta a la bolsa (neto cero) y no queda deduccion de mas")
    void deudaMayorQueLaBolsa() {
        var c = caso();
        aportesConfirma(c, "6000.00");
        respuesta = Optional.of(List.of(deuda("7000.00"), deuda("10.00")));

        var salida = cu().fondear(pedido(c, "fondeo-d2-" + c.e().turnoId()), c.ctx());

        assertThat(numero("SELECT total_deducciones FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId()))
                .isEqualByComparingTo("6000.00");
        assertThat(numero("SELECT monto_neto_a_entregar FROM entregas.entrega_fondo WHERE id = ?", salida.entregaId()))
                .isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.deduccion_entrega WHERE entrega_id = ?",
                        salida.entregaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: el mismo pedido de fondeo y la misma cobertura no duplican la deduccion ni la entrega")
    void reintento() {
        var c = caso();
        aportesConfirma(c, "6000.00");
        var d = deuda("40.00");
        respuesta = Optional.of(List.of(d));

        var primera = cu().fondear(pedido(c, "fondeo-d3-" + c.e().turnoId()), c.ctx());
        var segunda = cu().fondear(pedido(c, "fondeo-d3-" + c.e().turnoId()), c.ctx());

        assertThat(segunda.entregaId()).isEqualTo(primera.entregaId());
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.deduccion_entrega WHERE entrega_id = ?",
                        primera.entregaId()))
                .isEqualTo(1);
        // La base lo sostiene aunque alguien lo intente por otro camino: uq_deduccion_entrega_clave.
        boolean escrita = transaccion.execute(t -> new DeduccionRepositorio()
                .agregar(dsl, primera.entregaId(), d.coberturaId(), d.monto(), OffsetDateTime.now()));
        assertThat(escrita).isFalse();
        assertThat(numero("SELECT total_deducciones FROM entregas.entrega_fondo WHERE id = ?", primera.entregaId()))
                .isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("rechaza: sin respuesta de garantia no se fondea nada (AP-CU22-06) y no queda entrega ni deduccion")
    void garantiaCaida() {
        var c = caso();
        aportesConfirma(c, "6000.00");
        respuesta = Optional.empty();

        assertThatThrownBy(() -> cu().fondear(pedido(c, "fondeo-d4-" + c.e().turnoId()), c.ctx()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU22-06"));
        assertThat(entregasDelTurno(c)).isZero();
    }
}
