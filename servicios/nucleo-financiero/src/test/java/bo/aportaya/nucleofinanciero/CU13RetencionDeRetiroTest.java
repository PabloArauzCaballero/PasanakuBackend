package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M21 · IDCU-DINERO-037 — la retencion de un retiro la gobierna solo su orden: el titular no la cierra por la API,
 * no vence por politica y la base impide cerrarla fuera de su orden (R-BIL-38). Contra PostgreSQL real.
 */
class CU13RetencionDeRetiroTest extends BaseDeBilletera {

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

    private SalidaRetiro pedir(Escenario e, String clave) {
        return transaccion.execute(t -> retiroCU.solicitar(
                new EntradaRetiro(
                        clave,
                        e.cuenta(),
                        Dinero.de("400.00", Moneda.BOB),
                        Dinero.de("5.00", Moneda.BOB),
                        e.instrumento(),
                        true,
                        true),
                e.ctx()));
    }

    private String estadoDeLaRetencion(UUID retencionId) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencionId)
                .get(0, String.class);
    }

    private BigDecimal columnaDeLaCuenta(String columna, UUID cuenta) {
        String consulta =
                switch (columna) {
                    case "saldo_retenido" ->
                        "SELECT saldo_retenido FROM nucleo_financiero.cuenta_billetera WHERE id = ?";
                    case "saldo_disponible" ->
                        "SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id = ?";
                    default -> throw new IllegalArgumentException(columna);
                };
        return dslFixtura.fetchOne(consulta, cuenta).get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "rechaza: el titular no cierra la retencion de una orden de retiro viva (liberar ni ejecutar) y el saldo sigue retenido (R-BIL-38)")
    void elTitularNoCierraLaRetencionDelRetiro() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m21-titular");

        assertThatThrownBy(() -> transaccion.execute(t -> retencionCU.liberar(s.retencionId(), e.ctx())))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(x -> ((ErrorDeNegocio) x).codigo().valor())
                .isEqualTo("AP-CU13-05");
        assertThatThrownBy(() -> transaccion.execute(t -> retencionCU.ejecutar(s.retencionId(), e.ctx())))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(x -> ((ErrorDeNegocio) x).codigo().valor())
                .isEqualTo("AP-CU13-05");

        assertThat(estadoDeLaRetencion(s.retencionId())).isEqualTo("VIGENTE");
        assertThat(columnaDeLaCuenta("saldo_retenido", e.cuenta())).isEqualByComparingTo("400.00");
        assertThat(columnaDeLaCuenta("saldo_disponible", e.cuenta())).isEqualByComparingTo("600.00");
    }

    @Test
    @DisplayName("rechaza: el trabajo de vencimiento no libera la retencion de una orden viva (no tiene fecha de fin)")
    void laRetencionDelRetiroNoVence() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m21-vence");

        int vencidas = transaccion.execute(t -> retencionCU.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()))));

        assertThat(vencidas).isZero();
        assertThat(estadoDeLaRetencion(s.retencionId())).isEqualTo("VIGENTE");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT expira_en FROM nucleo_financiero.retencion_saldo WHERE id = ?", s.retencionId())
                        .get(0))
                .isNull();
    }

    @Test
    @DisplayName(
            "rechaza: un UPDATE directo sobre la retencion de una orden viva lo frena el trigger R-BIL-38; con la orden PAGADA el cierre de su flujo si pasa")
    void laBaseImpideCerrarFueraDeLaOrden() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m21-trigger");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET estado = 'LIBERADA' WHERE id = ?",
                        s.retencionId()))
                .hasMessageContaining("R-BIL-38");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET estado = 'EJECUTADA' WHERE id = ?",
                        s.retencionId()))
                .hasMessageContaining("R-BIL-38");
        assertThat(estadoDeLaRetencion(s.retencionId())).isEqualTo("VIGENTE");

        // La orden pagada ejecuta su retencion por su propio flujo.
        transaccion.execute(t -> retiroCU.confirmarPago(s.ordenRetiroId(), e.ctx()));
        assertThat(estadoDeLaRetencion(s.retencionId())).isEqualTo("EJECUTADA");
    }

    @Test
    @DisplayName("compensa: la orden RECHAZADA libera su retencion por su propio flujo y el saldo vuelve entero")
    void laOrdenRechazadaLiberaSuRetencion() {
        Escenario e = escenario();
        SalidaRetiro s = pedir(e, "m21-rechazo");
        transaccion.execute(t -> retiroCU.instruirPago(s.ordenRetiroId(), e.ctx()));

        transaccion.execute(t -> retiroCU.rechazar(s.ordenRetiroId(), "PROVEEDOR_RECHAZO", e.ctx()));

        assertThat(estadoDeLaRetencion(s.retencionId())).isEqualTo("LIBERADA");
        assertThat(columnaDeLaCuenta("saldo_disponible", e.cuenta())).isEqualByComparingTo("1000.00");
        assertThat(columnaDeLaCuenta("saldo_retenido", e.cuenta())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "rechaza: un retiro vivo por 400.00 de 1000.00 y una transferencia de 700.00 del mismo saldo, falla (no hay doble gasto)")
    void noHayDobleGasto() {
        Escenario e = escenario();
        pedir(e, "m21-doble");
        UUID destino = fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);

        assertThatThrownBy(() -> transaccion.execute(t -> transferenciaCU.ejecutar(
                        new EntradaTransferencia(
                                "m21-transf",
                                e.cuenta(),
                                destino,
                                Dinero.de("700.00", Moneda.BOB),
                                "doble gasto",
                                Optional.empty(),
                                Optional.empty()),
                        e.ctx())))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(columnaDeLaCuenta("saldo_disponible", e.cuenta())).isEqualByComparingTo("600.00");
    }
}
