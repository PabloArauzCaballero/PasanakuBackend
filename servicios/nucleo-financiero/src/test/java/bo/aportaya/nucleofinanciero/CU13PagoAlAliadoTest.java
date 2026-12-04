package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 / CU-139 · pagar al aliado (CORR-C H5.S1.M2): asiento, cuadre, comision, idempotencia y autorizacion. */
class CU13PagoAlAliadoTest extends BaseDePagoAlAliado {

    @Test
    @DisplayName(
            "Dada una retención COMPRA_A_ALIADO de Bs 120 · Cuando publicidad paga al aliado con comisión 0 · Entonces un solo asiento cuadrado: debe la persona 120, haber la obligación con aliados 120")
    void unAsientoCuadrado() {
        BigDecimal obligacionAntes = sistemaFx.saldoDelLibro(obligacion);
        BigDecimal ingresosAntes = sistemaFx.saldoDelLibro(ingresos);

        SalidaPago salida = pagar("pago-1", retencion, publicidad);

        assertThat(salida.montoAlAliado().toString()).isEqualTo("120.00");
        assertThat(salida.comision().toString()).isEqualTo("0.00");
        BigDecimal[] sumas = sistemaFx.sumas(salida.transaccionId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id=?",
                        salida.transaccionId()))
                .as("comision 0: la linea de ingresos se omite")
                .isEqualTo(2);
        // Cuadre desde el mayor (regla 91.1.5): saldo de la persona, de la obligacion y de los ingresos.
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        assertThat(sistemaFx.saldoDelLibro(obligacion).subtract(obligacionAntes))
                .isEqualByComparingTo("120.00");
        assertThat(sistemaFx.saldoDelLibro(ingresos).subtract(ingresosAntes)).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE id=? AND estado='EJECUTADA'",
                        retencion))
                .isEqualTo(1);
        sistemaFx.imprimir("pagarAlAliado 120.00 BOB comision 0", salida.transaccionId());
        System.out.println("CUADRE | persona=" + sistemaFx.saldoDelLibro(cuenta) + " (esperado 380.00: 500 - 120)"
                + " obligacion+=" + sistemaFx.saldoDelLibro(obligacion).subtract(obligacionAntes)
                + " (esperado 120.00) | consulta: SUM(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END)"
                + " FROM movimiento_billetera WHERE cuenta_billetera_id = ?");
    }

    @Test
    @DisplayName(
            "límite: comisión de Bs 3,33 (un porcentaje que tarifas ya redondeó) → el aliado recibe 116,67 y el asiento cuadra en 120")
    void comisionQueNoDivideExacto() {
        TARIFA.set(Optional.of(Dinero.de("3.33", Moneda.BOB)));
        BigDecimal ingresosAntes = sistemaFx.saldoDelLibro(ingresos);

        SalidaPago salida = pagar("pago-r", retencion, publicidad);

        assertThat(salida.comision().toString()).isEqualTo("3.33");
        assertThat(salida.montoAlAliado().toString()).isEqualTo("116.67");
        BigDecimal[] sumas = sistemaFx.sumas(salida.transaccionId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(sistemaFx.saldoDelLibro(ingresos).subtract(ingresosAntes)).isEqualByComparingTo("3.33");
        sistemaFx.imprimir("pagarAlAliado 120.00 BOB comision 3.33", salida.transaccionId());
    }

    @Test
    @DisplayName(
            "inválido: tarifas informa una comisión con más de 2 decimales → Dinero la rechaza al construirla; no hay residuo que absorber")
    void comisionConTresDecimales() {
        assertThatThrownBy(() -> Dinero.de(new BigDecimal("3.335"), Moneda.BOB)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName(
            "límite: comisión igual al precio → el aliado recibe 0 y la línea de obligación no puede ser 0: se rechaza antes de asentar")
    void comisionIgualAlPrecio() {
        TARIFA.set(Optional.of(Dinero.de("120.00", Moneda.BOB)));
        assertThatThrownBy(() -> pagar("pago-l", retencion, publicidad)).isInstanceOf(RuntimeException.class);
        assertThat(asientosDe(retencion)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE id=? AND estado='VIGENTE'",
                        retencion))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("inválido: tarifas no responde → AP-CU13-11, no se paga y la retención sigue VIGENTE (falla cerrado)")
    void tarifasCaido() {
        TARIFA.set(Optional.empty());
        assertThatThrownBy(() -> pagar("pago-t", retencion, publicidad))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-11"));
        assertThat(asientosDe(retencion)).isZero();
        // El disponible sigue siendo 500 - 120 retenidos: la plata sigue apartada, ni pagada ni devuelta.
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName(
            "idempotencia: la misma clave dos veces y otra clave sobre la misma retención → la misma transacción, un solo asiento")
    void idempotencia() {
        SalidaPago una = pagar("pago-2", retencion, publicidad);
        SalidaPago otra = pagar("pago-2", retencion, publicidad);
        SalidaPago tercera = pagar("pago-2b", retencion, publicidad);

        assertThat(otra.transaccionId()).isEqualTo(una.transaccionId());
        assertThat(tercera.transaccionId()).isEqualTo(una.transaccionId());
        assertThat(otra.repetida()).isTrue();
        assertThat(otra.montoAlAliado()).isEqualTo(una.montoAlAliado());
        assertThat(asientosDe(retencion)).isEqualTo(1);
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        System.out.println("IDEMPOTENCIA | pagarAlAliado x3 (2 claves) -> mismo transaccionId=" + una.transaccionId()
                + " asientos=" + asientosDe(retencion));
    }

    @Test
    @DisplayName(
            "autorización: un usuario final (aunque sea el titular) y otro servicio reciben AP-CU13-09; nada se mueve")
    void soloServicioDePublicidad() {
        for (ContextoSesion ajeno :
                List.of(contextoDe(usuario), contextoDe(fixtura.usuario()), comoServicio("SERVICIO_INVERSIONES"))) {
            assertThatThrownBy(() -> pagar("pago-x", retencion, ajeno))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-09"));
            assertThatThrownBy(() -> transaccion.execute(t -> {
                        pagoCU.marcarEjecucionPendiente(retencion, ajeno);
                        return null;
                    }))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-09"));
        }
        assertThat(asientosDe(retencion)).isZero();
    }

    @Test
    @DisplayName("motivo incompatible: una retención de inversión no se paga a un aliado (AP-CU13-05)")
    void motivoIncompatible() {
        UUID deInversion = retenerInversion(usuario, cuenta, "10.00", UUID.randomUUID());
        assertThatThrownBy(() -> pagar("pago-m", deInversion, publicidad))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"));
    }

    @Test
    @DisplayName(
            "reversa (91.6.4): la devolución después de pagar es un CONTRA-ASIENTO (CU-14): debe la obligación con aliados, haber la persona; el original queda intacto")
    void reversaConContraAsiento() {
        SalidaPago pago = pagar("pago-rev", retencion, publicidad);
        BigDecimal obligacionPagada = sistemaFx.saldoDelLibro(obligacion);

        var reverso = Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso(
                        "rev-" + pago.transaccionId(),
                        pago.transaccionId(),
                        "ERROR_OPERATIVO",
                        "Devolucion acordada de una compra a un aliado: la paga el aliado"),
                contextoDe(usuario),
                fixtura.usuario());

        BigDecimal[] sumas = sistemaFx.sumas(reverso.transaccionReversoId());
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE transaccion_id=?",
                        pago.transaccionId()))
                .as("el pago original conserva sus dos movimientos")
                .isEqualTo(2);
        assertThat(sistemaFx.saldoDelLibro(cuenta)).isEqualByComparingTo("500.00");
        assertThat(obligacionPagada.subtract(sistemaFx.saldoDelLibro(obligacion)))
                .isEqualByComparingTo("120.00");
        sistemaFx.imprimir("contra-asiento de pagarAlAliado (CU-14)", reverso.transaccionReversoId());
    }
}
