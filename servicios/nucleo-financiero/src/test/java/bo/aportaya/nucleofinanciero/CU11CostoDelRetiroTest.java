package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M23 · IDCU-DINERO-042 — el pago del retiro asienta la linea del costo: la persona paga el bruto, a custodia
 * sale el neto y la diferencia es ingreso de la plataforma. Contra PostgreSQL real; el asiento, el cuadre, la
 * idempotencia y la reversa son la evidencia 91.6.
 */
class CU11CostoDelRetiroTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private record Escenario(UUID usuario, UUID cuenta, UUID instrumento, ContextoSesion ctx) {}

    private Escenario escenario() {
        fixtura.tipoDeCambioDeHoy();
        custodia.cumpleEncaje();
        fixtura.limite("RETIRO", ESTANDAR, "MES", new BigDecimal("100000.00"), null);
        UUID usuario = fixtura.usuario();
        UUID cuenta = fixtura.billetera(usuario, ESTANDAR, BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("1000.00"));
        return new Escenario(
                usuario, cuenta, custodia.instrumentoDestino(usuario, true, true, null), contextoDe(usuario));
    }

    private SalidaRetiro pedir(Escenario e, String clave, String monto, String costo) {
        return transaccion.execute(t -> retiroCU.solicitar(
                new EntradaRetiro(
                        clave,
                        e.cuenta(),
                        Dinero.de(monto, Moneda.BOB),
                        Dinero.de(costo, Moneda.BOB),
                        e.instrumento(),
                        true,
                        true),
                e.ctx()));
    }

    private UUID ingresos() {
        return new FixturaDeSistema(dslFixtura, fixtura).ingresosDePlataforma("BOB");
    }

    private BigDecimal saldoDelLibro(UUID cuenta) {
        return dslFixtura
                .fetchOne(
                        """
                SELECT COALESCE(SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END), 0)
                  FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?
                """,
                        cuenta)
                .get(0, BigDecimal.class);
    }

    private String asiento(UUID transaccionId) {
        var filas = dslFixtura.fetch(
                """
                SELECT m.orden, c.tipo, m.sentido, m.monto, c.moneda
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE m.transaccion_id = ? ORDER BY m.orden
                """,
                transaccionId);
        var texto = new StringBuilder();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var f : filas) {
            BigDecimal monto = f.get(3, BigDecimal.class);
            boolean esDebito = "DEBITO".equals(f.get(2, String.class));
            debe = esDebito ? debe.add(monto) : debe;
            haber = esDebito ? haber : haber.add(monto);
            texto.append(" | ")
                    .append(f.get(1, String.class))
                    .append(esDebito ? " DEBE " : " HABER ")
                    .append(monto.toPlainString())
                    .append(' ')
                    .append(f.get(4, String.class).trim());
        }
        assertThat(debe).isEqualByComparingTo(haber);
        return texto + " | SUMA debe=" + debe.toPlainString() + " haber=" + haber.toPlainString();
    }

    @Test
    @DisplayName(
            "cuadre: un retiro de 400.00 con costo 5.00 se paga con tres patas, debe = haber = 400.00 y una linea de ingreso por 5.00, con la moneda en cada una")
    void asientoDeTresPatasQueCuadra() {
        Escenario e = escenario();
        BigDecimal ingresosAntes = saldoDelLibro(ingresos());
        BigDecimal puenteAntes = saldoDelLibro(puente);
        SalidaRetiro s = pedir(e, "m23-pago", "400.00", "5.00");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));

        var pago = transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));

        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id = ?",
                        pago.transaccionId()))
                .isEqualTo(3);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE m.transaccion_id = ? AND c.tipo = 'PLATAFORMA_INGRESOS'
                           AND m.sentido = 'CREDITO' AND m.monto = 5.00
                        """,
                        pago.transaccionId()))
                .isEqualTo(1);
        assertThat(saldoDelLibro(ingresos()).subtract(ingresosAntes)).isEqualByComparingTo("5.00");
        assertThat(saldoDelLibro(puente).subtract(puenteAntes)).isEqualByComparingTo("395.00");
        assertThat(saldoDelLibro(e.cuenta())).isEqualByComparingTo("600.00");
        System.out.println("M23 ASIENTO" + asiento(pago.transaccionId()));
    }

    @Test
    @DisplayName(
            "reintento: repetir la confirmacion de un retiro ya pagado se rechaza y no duplica ningun asiento ni el ingreso")
    void repetirElPagoNoDuplica() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m23-idem", "400.00", "5.00");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));
        transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));
        BigDecimal ingresosTrasElPrimero = saldoDelLibro(ingresos());

        assertThatThrownBy(() -> transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx())))
                .isInstanceOf(ErrorDeNegocio.class);

        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?",
                        s.ordenRetiroId()))
                .isEqualTo(1);
        assertThat(saldoDelLibro(ingresos())).isEqualByComparingTo(ingresosTrasElPrimero);
        // La unicidad de la clave la garantiza la base (indice UNIQUE), no un SELECT previo: otra transaccion con la
        // misma clave de idempotencia no entra.
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.transaccion_billetera
                            (id, tipo, origen_tipo, origen_id, canal, monto_total, moneda, clave_idempotencia, estado, creada_en)
                        VALUES (gen_random_uuid(), 'RETIRO', 'ORDEN_RETIRO', ?, 'API', 400.00, 'BOB', ?, 'APLICADA', now())
                        """,
                        s.ordenRetiroId(),
                        "retiro:" + s.ordenRetiroId()))
                .hasMessageContaining("clave");
    }

    @Test
    @DisplayName("cuadre: un retiro con costo cero se paga con dos patas y sin linea de ingreso en cero")
    void sinCostoNoHayTerceraPata() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m23-cero", "100.00", "0.00");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));

        var pago = transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));

        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id = ?",
                        pago.transaccionId()))
                .isEqualTo(2);
        asiento(pago.transaccionId());
    }

    @Test
    @DisplayName(
            "compensa: la reversa (CU-14) de un retiro pagado con costo espeja las tres patas, el ingreso vuelve a su valor anterior y la persona recupera el bruto")
    void reversaDelPagoConCosto() {
        Escenario e = escenario();
        BigDecimal ingresosAntes = saldoDelLibro(ingresos());
        SalidaRetiro s = pedir(e, "m23-reversa", "400.00", "5.00");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));
        var pago = transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));
        // Quien retiro no pide el reverso de su propio retiro (R-BIL-46).
        var pide = Reversos.otraPersona(e.ctx(), fixtura.usuario());
        UUID solicitud = transaccion
                .execute(x -> reversoCU.solicitar(
                        new EntradaReverso(
                                "m23-rev",
                                pago.transaccionId(),
                                "ERROR_OPERATIVO",
                                "Retiro pagado a una cuenta equivocada, se devuelve el importe a la persona"),
                        bo.aportaya.nucleofinanciero.dominio.Ajenos.NINGUNO,
                        pide))
                .solicitudId();

        var reverso = transaccion.execute(x -> reversoCU.autorizar(
                solicitud,
                bo.aportaya.nucleofinanciero.dominio.Ajenos.NINGUNO,
                Reversos.otraPersona(e.ctx(), fixtura.usuario())));

        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id = ?",
                        reverso.transaccionReversoId()))
                .isEqualTo(3);
        assertThat(saldoDelLibro(ingresos())).isEqualByComparingTo(ingresosAntes);
        assertThat(saldoDelLibro(e.cuenta())).isEqualByComparingTo("1000.00");
        System.out.println("M23 CONTRA-ASIENTO" + asiento(reverso.transaccionReversoId()));
    }
}
