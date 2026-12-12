package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M22 · IDCU-DEFECTO-041 — R-BIL-11b frena el ALTA y la transicion hacia AUTORIZADA,
 * y solo por la moneda de la orden. Contra PostgreSQL real (el trigger es de la base).
 */
class CU11EncajePorMonedaYTransicionTest extends BaseDeBilletera {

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
        fixtura.acreditar(cuenta, new BigDecimal("500.00"));
        return new Escenario(
                usuario, cuenta, custodia.instrumentoDestino(usuario, true, true, null), contextoDe(usuario));
    }

    private SalidaRetiro pedir(Escenario e, String clave) {
        return transaccion.execute(t -> retiroCU.solicitar(
                new EntradaRetiro(
                        clave,
                        e.cuenta(),
                        Dinero.de("50.00", Moneda.BOB),
                        Dinero.de("5.00", Moneda.BOB),
                        e.instrumento(),
                        true,
                        true),
                e.ctx()));
    }

    @Test
    @DisplayName(
            "Dado un encaje roto en BOB · Cuando una orden BOB ya EN_PROCESO pasa a PAGADA · Entonces la transición se acepta")
    void enProcesoSePagaConElEncajeRoto() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m22-pagar");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));
        custodia.noCumpleEncaje("BOB");

        transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));

        assertThat(dsl.fetchValue("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", s.ordenRetiroId()))
                .isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "Dado un encaje roto en USD · Cuando se pide un retiro en BOB · Entonces el alta se acepta (otra moneda no afecta)")
    void encajeRotoEnOtraMonedaNoFrena() {
        Escenario e = escenario();
        custodia.noCumpleEncaje("USD");

        SalidaRetiro s = pedir(e, "m22-usd");

        assertThat(s.ordenRetiroId()).isNotNull();
    }

    @Test
    @DisplayName(
            "Dado un encaje roto en BOB · Cuando una orden BOB pendiente intenta pasar a AUTORIZADA · Entonces R-BIL-11 la rechaza")
    void autorizarConElEncajeRotoSeRechaza() {
        Escenario e = escenario();
        UUID orden = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.orden_retiro
                    (id, cuenta_billetera_id, instrumento_destino_id, solicitada_por,
                     monto_solicitado, costo_retiro, monto_neto, moneda, estado,
                     mfa_verificado, clave_idempotencia, solicitada_en)
                VALUES (?, ?, ?, ?, 10.00, 1.00, 9.00, 'BOB', 'PENDIENTE', true, 'm22-autorizar', now())
                """,
                orden,
                e.cuenta(),
                e.instrumento(),
                e.usuario());
        custodia.noCumpleEncaje("BOB");

        assertThat(
                        rechazaLaBase(
                                "UPDATE nucleo_financiero.orden_retiro SET estado = 'AUTORIZADA' WHERE clave_idempotencia = 'm22-autorizar'"))
                .contains("R-BIL-11");
    }
}
