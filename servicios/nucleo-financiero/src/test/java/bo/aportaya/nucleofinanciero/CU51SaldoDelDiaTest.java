package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 238 · el cierre de un dia guarda lo que decia el libro al terminar ese dia, no el saldo de cuando se cierra. */
class CU51SaldoDelDiaTest extends BaseDeCierreDelLibro {

    @Test
    @DisplayName(
            "Dada una cuenta con movimientos a las 23:59:59 y a las 00:00:00 de La Paz · Cuando se cierran los dos días · Entonces cada uno va a su día y el final de uno es el inicial del siguiente")
    void medianocheDeLaPaz() {
        var p = personaDesde("2023-03-01T08:00:00");
        entra(p.cuenta(), "100.00", enLaPaz("2023-03-10T23:59:59"));
        entra(p.cuenta(), "50.00", enLaPaz("2023-03-11T00:00:00"));
        sale(p.cuenta(), "30.00", enLaPaz("2023-03-11T15:00:00"));

        cerrar("2023-03-10");
        cerrar("2023-03-11");

        assertThat(sellado(p.cuenta(), "2023-03-10")).containsExactly("100.00|0.00|1");
        assertThat(sellado(p.cuenta(), "2023-03-11")).containsExactly("120.00|0.00|2");
    }

    @Test
    @DisplayName(
            "cuadre: varios dias atrasados cerrados en orden dan, cuenta por cuenta, lo mismo que el libro de cada dia")
    void variosDiasAtrasados() {
        var p = personaDesde("2023-04-01T08:00:00");
        entra(p.cuenta(), "500.00", enLaPaz("2023-04-02T10:00:00"));
        sale(p.cuenta(), "120.50", enLaPaz("2023-04-04T21:30:00"));
        // Ya se movio plata despues de esos dias: ninguno la tiene que mostrar.
        entra(p.cuenta(), "9000.00", enLaPaz("2023-06-01T10:00:00"));

        for (int dia = 1; dia <= 5; dia++) {
            String fecha = "2023-04-0" + dia;
            cerrar(fecha);
            var fin = LocalDate.parse(fecha).plusDays(1) + " 00:00:00-04";
            var distintas = dueno.fetch(
                    """
                    SELECT s.cuenta_billetera_id FROM nucleo_financiero.saldo_diario_billetera s
                     WHERE s.fecha = CAST(? AS date)
                       AND s.saldo_disponible + s.saldo_retenido <> COALESCE(
                             (SELECT SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END)
                                FROM nucleo_financiero.movimiento_billetera m
                               WHERE m.cuenta_billetera_id = s.cuenta_billetera_id
                                 AND m.registrado_en < CAST(? AS timestamptz)), 0)
                    """,
                    fecha,
                    fin);
            assertThat(distintas).as(fecha).isEmpty();
            var total = dueno.fetchOne(
                    """
                    SELECT (SELECT SUM(saldo_disponible + saldo_retenido)
                              FROM nucleo_financiero.saldo_diario_billetera WHERE fecha = CAST(? AS date))
                         - (SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
                              FROM nucleo_financiero.movimiento_billetera WHERE registrado_en < CAST(? AS timestamptz))
                    """,
                    fecha,
                    fin);
            assertThat(total.get(0, BigDecimal.class)).as("total " + fecha).isEqualByComparingTo("0");
        }
        assertThat(sellado(p.cuenta(), "2023-04-01")).containsExactly("0.00|0.00|0");
        assertThat(sellado(p.cuenta(), "2023-04-03")).containsExactly("500.00|0.00|0");
        assertThat(sellado(p.cuenta(), "2023-04-05")).containsExactly("379.50|0.00|0");
        var ruptura = propia.execute(t -> cierre.primeraRuptura(p.cuenta(), contabilidad));
        assertThat(ruptura).isEmpty();
    }

    @Test
    @DisplayName(
            "Dada plata retenida ese día y liberada después · Cuando se cierra · Entonces el día la muestra retenida")
    void loRetenidoEseDia() {
        var p = personaDesde("2023-05-01T08:00:00");
        entra(p.cuenta(), "100.00", enLaPaz("2023-05-02T10:00:00"));
        retencion(p, "40.00", "LIBERADA", "2023-05-02T12:00:00", "2023-05-03T09:00:00");
        retencion(p, "7.00", "LIBERADA", "2023-05-02T12:00:00", "2023-05-02T18:00:00");
        retencion(p, "25.00", "VIGENTE", "2023-05-03T12:00:00", null);

        cerrar("2023-05-02");
        cerrar("2023-05-03");

        assertThat(sellado(p.cuenta(), "2023-05-02")).containsExactly("60.00|40.00|1");
        assertThat(sellado(p.cuenta(), "2023-05-03")).containsExactly("75.00|25.00|0");
    }

    @Test
    @DisplayName("limite: la cuenta abierta despues de ese dia no entra, y la que hoy esta bloqueada si")
    void queCuentasEntran() {
        var nueva = personaDesde("2023-05-12T00:00:00");
        var bloqueada = personaDesde("2023-05-01T08:00:00");
        entra(bloqueada.cuenta(), "80.00", enLaPaz("2023-05-10T10:00:00"));
        dueno.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CONGELADA' WHERE id = ?", bloqueada.cuenta());

        cerrar("2023-05-11");

        assertThat(sellado(nueva.cuenta(), "2023-05-11")).isEmpty();
        assertThat(sellado(bloqueada.cuenta(), "2023-05-11")).containsExactly("80.00|0.00|0");
    }

    @Test
    @DisplayName("reintento: cerrar de nuevo, con plata movida en el medio, no cambia el dia cerrado")
    void repetir() {
        var p = personaDesde("2023-05-20T08:00:00");
        entra(p.cuenta(), "10.00", enLaPaz("2023-05-21T10:00:00"));
        var primero = cerrar("2023-05-21");
        entra(p.cuenta(), "5.00", enLaPaz("2023-05-22T10:00:00"));

        var segundo = cerrar("2023-05-21");

        assertThat(segundo.yaExistia()).isTrue();
        assertThat(segundo.cierreId()).isEqualTo(primero.cierreId());
        assertThat(sellado(p.cuenta(), "2023-05-21")).containsExactly("10.00|0.00|1");
    }

    @Test
    @DisplayName(
            "Dado un día cerrado después de que se movió más plata · Cuando la persona baja su extracto de ese día · Entonces sale, y no dice que los saldos no coinciden")
    void elExtractoDeEseDia() {
        var p = personaDesde("2023-06-01T08:00:00");
        entra(p.cuenta(), "500.00", enLaPaz("2023-06-12T10:00:00"));
        sale(p.cuenta(), "100.00", enLaPaz("2023-06-12T11:00:00"));

        cerrar("2023-06-10");

        assertThat(sellado(p.cuenta(), "2023-06-10")).containsExactly("0.00|0.00|0");
        assertThat(armar.armar(p.cuenta(), LocalDate.parse("2023-06-10"), LocalDate.parse("2023-06-10"), false, p.ctx())
                        .contradiccion())
                .isEmpty();
        assertThat(bajar(p, "2023-06-10", "2023-06-10", Formato.CSV)).isNotNull();
    }

    @Test
    @DisplayName(
            "Dada una compra retenida después de ese día · Cuando la persona baja su extracto de ese día · Entonces no lo cambia ni lo traba, esté cerrado o no")
    void unaRetencionPosterior() {
        var p = personaDesde("2023-07-01T08:00:00");
        entra(p.cuenta(), "100.00", enLaPaz("2023-07-03T10:00:00"));
        sale(p.cuenta(), "100.00", enLaPaz("2023-07-10T10:00:00"));
        entra(p.cuenta(), "160.00", enLaPaz("2023-07-11T10:00:00"));
        // Hoy tiene 160 retenidos: el saldo del 10 fue cero, no -160.
        retencion(p, "160.00", "VIGENTE", "2023-07-12T10:00:00", null);
        var dia = LocalDate.parse("2023-07-10");

        assertThat(armar.armar(p.cuenta(), dia, dia, false, p.ctx())).satisfies(CU51SaldoDelDiaTest::terminaEnCero);
        cerrar("2023-07-10");
        assertThat(armar.armar(p.cuenta(), dia, dia, false, p.ctx())).satisfies(CU51SaldoDelDiaTest::terminaEnCero);
        assertThat(sellado(p.cuenta(), "2023-07-10")).containsExactly("0.00|0.00|1");
    }

    private static void terminaEnCero(bo.aportaya.nucleofinanciero.aplicacion.ArmarExtracto.Armado extracto) {
        assertThat(extracto.contradiccion()).isEmpty();
        assertThat(extracto.extracto().saldoFinal().monto()).isEqualByComparingTo("0");
    }

    private static void retencion(Persona p, String monto, String estado, String creada, String liberada) {
        dueno.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo
                    (cuenta_billetera_id, motivo, monto, estado, expira_en, creada_en, liberada_en)
                VALUES (?, 'DISPUTA', ?, ?, now() + interval '30 days', CAST(? AS timestamptz), CAST(? AS timestamptz))
                """,
                p.cuenta(),
                new BigDecimal(monto),
                estado,
                enLaPaz(creada),
                liberada == null ? null : enLaPaz(liberada));
    }
}
