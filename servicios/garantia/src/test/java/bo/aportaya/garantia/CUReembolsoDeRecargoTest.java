package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.ReembolsoAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * CU-19 sobre un recargo por mora: lo que sale de la billetera del fondo tiene que salir del fondo, entero o en partes, y sin
 * importar si el recargo ya se habia anotado. Contra PostgreSQL real y con el rol del servicio.
 */
class CUReembolsoDeRecargoTest extends BaseDeRecargoYReverso {

    private static ReembolsoAplicado reembolso(Caso c, String monto) {
        return reembolso(c, monto, Moneda.BOB, "FONDO_GARANTIA");
    }

    private static ReembolsoAplicado reembolso(Caso c, String monto, Moneda moneda, String destino) {
        return new ReembolsoAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.recargo().transaccionId(),
                UUID.randomUUID(),
                c.grupo(),
                Dinero.de("25.00", moneda),
                Dinero.de(monto, moneda),
                destino);
    }

    private static ReembolsoAplicado conOtroEvento(ReembolsoAplicado r) {
        return new ReembolsoAplicado(
                UUID.randomUUID(),
                r.correlationId(),
                r.transaccionOriginalId(),
                r.transaccionDevolucionId(),
                r.grupoId(),
                r.montoOriginal(),
                r.monto(),
                r.destino());
    }

    private Resultado reembolsar(ReembolsoAplicado r) {
        return COMO_SERVICIO.execute(t -> ingreso.reembolsar(r));
    }

    /** El saldo es el esperado y es la suma de los movimientos: un recargo y un ajuste por cada devolucion. */
    private void queda(Caso c, String saldo, int devoluciones) {
        assertThat((BigDecimal) dslFixtura.fetchValue(
                        "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                .isEqualByComparingTo(saldo);
        var m = dslFixtura.fetchSingle(
                """
                SELECT count(*) FILTER (WHERE tipo = 'RECARGO_MORA')::int,
                       count(*) FILTER (WHERE tipo = 'AJUSTE_CONTABLE' AND referencia_tipo = 'REEMBOLSO')::int,
                       200 + sum(CASE tipo WHEN 'RECARGO_MORA' THEN monto WHEN 'AJUSTE_CONTABLE' THEN -monto ELSE 0 END)
                  FROM garantia.movimiento_fondo WHERE fondo_id = ?
                """,
                c.fondo());
        assertThat(m.get(0)).isEqualTo(1);
        assertThat(m.get(1)).isEqualTo(devoluciones);
        assertThat((BigDecimal) m.get(2)).isEqualByComparingTo(saldo);
    }

    @Test
    @DisplayName(
            "cuadre: reembolsar el recargo entero lo saca del fondo, con un AJUSTE_CONTABLE que apunta a la devolucion")
    void entero() {
        var c = caso();
        anotar(c.recargo());
        assertThat(reembolsar(reembolso(c, "25.00"))).isEqualTo(Resultado.REEMBOLSADO);
        queda(c, "200.00", 1);
    }

    @Test
    @DisplayName(
            "fuera de orden: el reembolso parcial llega ANTES que el recargo; al llegar el recargo no se suma otra vez")
    void antesQueElRecargo() {
        var c = caso();
        assertThat(reembolsar(reembolso(c, "10.00"))).isEqualTo(Resultado.REEMBOLSADO);
        queda(c, "215.00", 1);
        assertThat(anotar(c.recargo())).isEqualTo(Resultado.DUPLICADO);
        queda(c, "215.00", 1);
    }

    @Test
    @DisplayName(
            "evento duplicado: dos partes y el recargo, repetidos y en cualquier orden, descuentan cada parte una vez")
    void enCualquierOrden() throws Exception {
        for (int orden = 0; orden < 720; orden += 17) {
            var c = caso();
            var una = reembolso(c, "10.00");
            var otra = reembolso(c, "5.50");
            List<Callable<Resultado>> llegadas = new ArrayList<>(List.of(
                    () -> anotar(c.recargo()),
                    () -> anotar(c.recargo()),
                    () -> reembolsar(una),
                    () -> reembolsar(una),
                    () -> reembolsar(conOtroEvento(una)),
                    () -> reembolsar(otra)));
            // Una permutacion distinta por numero de orden (son 6! = 720): repetible, sin azar.
            for (int resto = orden, quedan = llegadas.size(); quedan > 0; resto /= quedan, quedan--) {
                llegadas.remove(resto % quedan).call();
            }
            queda(c, "209.50", 2);
        }
    }

    @Test
    @DisplayName("concurrencia: el recargo y sus dos reembolsos a la vez, 60 rondas; el fondo termina siempre igual")
    @Timeout(120)
    void aLaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(5)) {
            for (int ronda = 0; ronda < 60; ronda++) {
                var c = caso();
                var una = reembolso(c, "10.00");
                var otra = reembolso(c, "15.00");
                List<Callable<Resultado>> llegadas = List.of(
                        () -> anotar(c.recargo()),
                        () -> reembolsar(una),
                        () -> reembolsar(una),
                        () -> reembolsar(otra),
                        () -> reembolsar(conOtroEvento(otra)));
                for (var f : hilos.invokeAll(llegadas)) {
                    f.get();
                }
                queda(c, "200.00", 2);
            }
        }
    }

    @Test
    @DisplayName("compatibilidad: el reembolso de una cuota comun (salio del grupo) no toca el fondo")
    void deUnaCuota() {
        var c = caso();
        assertThat(reembolsar(reembolso(c, "25.00", Moneda.BOB, "GRUPO"))).isEqualTo(Resultado.NO_ES_DEL_FONDO);
        assertThat(dslFixtura.fetchCount(dslFixtura
                        .selectFrom("garantia.movimiento_fondo")
                        .where("fondo_id = ? AND tipo <> 'CONSTITUCION'", c.fondo())))
                .isZero();
    }

    @Test
    @DisplayName(
            "compatibilidad: un recargo de quien espero (fue al grupo), reembolsado entero o en parte, no toca el fondo")
    void deQuienEspero() {
        for (String monto : List.of("10.00", "25.00")) {
            var c = caso();
            var r = c.recargo();
            anotar(new bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado(
                    r.eventoId(), r.correlationId(), r.transaccionId(), r.grupoId(), r.monto(), "QUIEN_ESPERO"));
            reembolsar(reembolso(c, monto, Moneda.BOB, "GRUPO"));
            assertThat((BigDecimal) dslFixtura.fetchValue(
                            "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                    .isEqualByComparingTo("200.00");
            assertThat(dslFixtura.fetchCount(dslFixtura
                            .selectFrom("garantia.movimiento_fondo")
                            .where("fondo_id = ? AND tipo IN ('RECARGO_MORA', 'AJUSTE_CONTABLE')", c.fondo())))
                    .isZero();
        }
    }

    @Test
    @DisplayName("rechaza un reembolso en otra moneda que la del fondo: no mueve nada ni marca el evento")
    void otraMoneda() {
        var c = caso();
        var r = reembolso(c, "10.00", Moneda.USD, "FONDO_GARANTIA");
        assertThatThrownBy(() -> reembolsar(r)).hasMessageContaining("tipo de cambio");
        assertThat((BigDecimal) dslFixtura.fetchValue(
                        "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                .isEqualByComparingTo("200.00");
        assertThat(dslFixtura.fetchCount(
                        dslFixtura.selectFrom("garantia.evento_consumido").where("id_evento = ?", r.eventoId())))
                .isZero();
    }
}
