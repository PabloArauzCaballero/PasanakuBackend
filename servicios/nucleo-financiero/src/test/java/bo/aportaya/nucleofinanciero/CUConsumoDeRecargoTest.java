package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H1.S2.M1 — el recargo por mora cobrado va al FONDO DEL GRUPO, no al pozo ni a la empresa (D34). La billetera
 * del participante baja, la de sistema {@code FONDO_GARANTIA} sube, la del grupo no se mueve, y el mayor asienta DEBE
 * usuarios / HABER {@code FONDO_DE_GARANTIA}.
 */
class CUConsumoDeRecargoTest extends BaseDeRecargo {

    private int asientos(UUID transaccion) {
        return contar("SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", transaccion);
    }

    @Test
    @DisplayName(
            "cuadre: un recargo de Bs 25 cobrado baja la billetera del participante, sube la del fondo, NO mueve la"
                    + " del grupo, y el mayor asienta DEBE usuarios / HABER reserva del fondo por 25")
    void elRecargoVaAlFondo() {
        var a = aporte("100.00");
        UUID fondo = fondoDe(a.grupo());
        BigDecimal fondoAntes = saldoDelLibro(fondo);
        BigDecimal reservaAntes = saldoDelMayor(reservaRespaldo);
        BigDecimal gruposAntes = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));

        var salida = procesar(recargo(a, "25.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("75.00");
        assertThat(saldoDelLibro(fondo).subtract(fondoAntes)).isEqualByComparingTo("25.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        // El mayor: la reserva del fondo sube 25 y la de grupos no se mueve.
        assertThat(saldoDelMayor(reservaRespaldo).subtract(reservaAntes)).isEqualByComparingTo("25.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(gruposAntes))
                .isEqualByComparingTo("0.00");
        var partidas = dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber, m.moneda FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE m.asiento_id = ? ORDER BY m.debe DESC
                """,
                salida.asientoId().orElseThrow());
        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0).get(0)).isEqualTo(MAPEO.get("SALDO_USUARIOS.BOB"));
        assertThat((BigDecimal) partidas.get(0).get(1)).isEqualByComparingTo("25.00");
        assertThat(partidas.get(1).get(0)).isEqualTo(reservaRespaldo);
        assertThat((BigDecimal) partidas.get(1).get(2)).isEqualByComparingTo("25.00");
        assertThat(partidas).allSatisfy(p -> assertThat(p.get(3)).isEqualTo("BOB"));
        // La transaccion del libro se llama por lo que es, y el hecho dice adonde fue.
        assertThat(dsl.fetchOne(
                                "SELECT tipo FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionId().orElseThrow())
                        .get(0))
                .isEqualTo("RECARGO_MORA");
        assertThat(dsl.fetchOne(
                                """
                                SELECT payload->>'destino' FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.aporte_aplicado' AND agregado_id = ?
                                """,
                                a.obligacion())
                        .get(0))
                .isEqualTo("FONDO_GARANTIA");
        System.out.println("ASIENTO | recargo pago | DEBE " + MAPEO.get("SALDO_USUARIOS.BOB") + " 25.00 | HABER "
                + reservaRespaldo + " 25.00 | participante 100.00 -> " + saldoDelLibro(a.billetera())
                + " | fondo +" + saldoDelLibro(fondo).subtract(fondoAntes) + " | grupo "
                + saldoDelLibro(a.billeteraDelGrupo()));
    }

    @Test
    @DisplayName("evento duplicado: el mismo recargo dos veces (mismo id de evento) mueve el dinero UNA vez")
    void duplicado() {
        var a = aporte("100.00");
        var e = recargo(a, "25.00");

        var primero = procesar(e);
        var segundo = procesar(e);

        assertThat(primero.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(segundo.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("75.00");
        assertThat(asientos(primero.transaccionId().orElseThrow())).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: el productor republica el mismo pago con OTRO id de evento · un solo asiento, misma"
            + " transaccion")
    void reintento() {
        var a = aporte("100.00");
        var e = recargo(a, "25.00");

        var primero = procesar(e);
        var segundo = procesar(reenviado(e));

        assertThat(segundo.resultado()).isEqualTo(Resultado.YA_APLICADO);
        assertThat(segundo.transaccionId()).isEqualTo(primero.transaccionId());
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("75.00");
        assertThat(asientos(primero.transaccionId().orElseThrow())).isEqualTo(1);
    }

    @Test
    @DisplayName("compatibilidad: un evento SIN tipo (productor anterior) sigue yendo al grupo, como siempre")
    void sinTipoVaAlGrupo() {
        var a = aporte("100.00");

        procesar(cobrado(a, "25.00"));

        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("rechaza un recargo sin mapeo contable del fondo (AP-CU24-02): no se mueve nada ni se marca el evento")
    void sinMapeoDelFondo() {
        var a = aporte("100.00");
        var sinReserva = new HashMap<>(MAPEO);
        sinReserva.remove("FONDO_DE_GARANTIA.BOB");
        var consumoSinReserva = armar(libroReal, sinReserva);
        var e = recargo(a, "25.00");

        assertThatThrownBy(() -> transaccion.execute(t -> consumoSinReserva.procesar(e)))
                .satisfies(ex -> assertThat(codigo(ex)).isEqualTo("AP-CU24-02"));
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(marcas(e.eventoId())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza un recargo con la billetera del fondo congelada (AP-CU12-03): el recargo no cae en el pozo, no se"
                    + " marca, y el reproceso lo aplica cuando el fondo vuelve a estar activo")
    void sinBilleteraDelFondo() {
        var a = aporte("100.00");
        UUID fondo = fondoDe(a.grupo());
        var e = recargo(a, "25.00");
        dslFixtura.execute("UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CONGELADA' WHERE id = ?", fondo);
        try {
            assertThatThrownBy(() -> procesar(e))
                    .satisfies(ex -> assertThat(codigo(ex)).isEqualTo("AP-CU12-03"));
            assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("100.00");
            assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
            assertThat(marcas(e.eventoId())).isZero();
        } finally {
            dslFixtura.execute("UPDATE nucleo_financiero.cuenta_billetera SET estado = 'ACTIVA' WHERE id = ?", fondo);
        }

        assertThat(procesar(e).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("75.00");
    }

    @Test
    @DisplayName("compensa: reversar (CU-14) el recargo cobrado devuelve los Bs 25 al participante y se los descuenta"
            + " a la billetera del fondo, con una transaccion REVERSO; la original queda intacta")
    void reversaDelRecargo() {
        var a = aporte("100.00");
        UUID fondo = fondoDe(a.grupo());
        BigDecimal fondoAntes = saldoDelLibro(fondo);
        var aplicado = procesar(recargo(a, "25.00"));
        UUID original = aplicado.transaccionId().orElseThrow();

        var salida = Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso(
                        "rev-recargo-" + original,
                        original,
                        "ERROR_OPERATIVO",
                        "El recargo se cobro sobre una cuota que estaba en gracia"),
                contextoDe(fixtura.usuario()),
                fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isFalse();
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(fondo).subtract(fondoAntes)).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE id = ? AND tipo = 'REVERSO'",
                        salida.transaccionReversoId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id = ?",
                        original))
                .isEqualTo(2);
    }

    private AporteCobrado recargoDeUnFondoQueNoAlcanzo(Aporte a, String monto) {
        var base = recargo(a, monto);
        return new AporteCobrado(
                base.eventoId(),
                base.correlationId(),
                base.pagoId(),
                base.obligacionId(),
                base.grupoId(),
                base.usuarioId(),
                base.monto(),
                base.canal(),
                base.tipo(),
                java.util.Optional.of(true),
                java.util.Optional.empty());
    }

    @Test
    @DisplayName("D34 · el grupo todavia no tiene billetera del fondo: el consumo la abre, una sola vez, y el recargo"
            + " cae ahi (no en el pozo ni en una cuenta de sistema)")
    void abreElFondoDelGrupoSiFalta() {
        var a = aporte("100.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'FONDO_GRUPO' AND grupo_id = ?",
                        a.grupo()))
                .isZero();

        procesar(recargo(a, "10.00"));
        procesar(recargo(a, "5.00"));

        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'FONDO_GRUPO' AND grupo_id = ?",
                        a.grupo()))
                .isEqualTo(1);
        assertThat(saldoDelLibro(fondoDe(a.grupo()))).isEqualByComparingTo("15.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("85.00");
    }

    @Test
    @DisplayName("D34 · el fondo de OTRO grupo no recibe: cada grupo tiene el suyo")
    void cadaGrupoTieneSuFondo() {
        var a = aporte("100.00");
        var b = aporte("100.00");

        procesar(recargo(a, "10.00"));

        assertThat(saldoDelLibro(fondoDe(a.grupo()))).isEqualByComparingTo("10.00");
        assertThat(saldoDelLibro(fondoDe(b.grupo()))).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "D34 · el fondo no alcanzo a cubrir la cuota: el recargo va a quien espero (la billetera del grupo), con el"
                    + " mismo asiento SALDO_GRUPOS y nunca a una cuenta de sistema")
    void siElFondoNoAlcanzoVaAQuienEspero() {
        var a = aporte("100.00");

        var salida = procesar(recargoDeUnFondoQueNoAlcanzo(a, "25.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("25.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'FONDO_GRUPO' AND grupo_id = ?",
                        a.grupo()))
                .isZero();
        assertThat(dsl.fetchOne(
                                "SELECT tipo FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionId().orElseThrow())
                        .get(0))
                .isEqualTo("RECARGO_MORA");
        assertThat(dsl.fetchOne(
                                """
                                SELECT payload->>'destino' FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.aporte_aplicado' AND agregado_id = ?
                                """,
                                a.obligacion())
                        .get(0))
                .isEqualTo("QUIEN_ESPERO");
    }

    @Test
    @DisplayName(
            "D34 · evidencia 91.6 (cuadre): el asiento del recargo suma debe = haber y el mayor de la reserva del fondo"
                    + " sube exactamente lo cobrado; redondeo: el recargo llega ya al centavo, no se parte")
    void cuadreDelAsiento() {
        var a = aporte("100.00");
        BigDecimal reservaAntes = saldoDelMayor(reservaRespaldo);

        var salida = procesar(recargo(a, "3.33"));

        var suma = dsl.fetchOne(
                "SELECT sum(debe), sum(haber) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                salida.asientoId().orElseThrow());
        assertThat((BigDecimal) suma.get(0)).isEqualByComparingTo((BigDecimal) suma.get(1));
        assertThat((BigDecimal) suma.get(0)).isEqualByComparingTo("3.33");
        assertThat(saldoDelMayor(reservaRespaldo).subtract(reservaAntes)).isEqualByComparingTo("3.33");
    }
}
