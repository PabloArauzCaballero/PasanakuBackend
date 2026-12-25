package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-22 · CU-14 sobre un aporte: la cuota PAGADA cuyo aporte se reversa vuelve a {@code PENDIENTE}, o a {@code EN_MORA} si
 * ya vencio. Niveles correcto y limite; los invalidos estan en {@link CU14ReversaDeAporteRechazosTest}. El productor del
 * evento es un doble de contrato; NO esta cubierto el recorrido con Kafka y nucleo reales.
 */
class CU14ReversaDeAporteTest extends BaseDeReversaDeAporte {

    @Test
    @DisplayName("Dado un aporte de Bs 500 que dejo la cuota PAGADO · Cuando nucleo reversa su transaccion de billetera"
            + " (CU-14) · Entonces el pago queda REVERSADO y la cuota vuelve a PENDIENTE con Bs 0 pagados")
    void laCuotaVuelveAPendiente() {
        Caso c = pagado("500.00", 10);
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");

        var salida = revertir(reverso(c.obligacion(), "500.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(salida.pagoId()).contains(c.pago());
        assertThat(salida.estadoDeLaObligacion()).contains("PENDIENTE");
        assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(pagosVigentes(c.obligacion())).isEqualByComparingTo(pagadoDe(c.obligacion()));
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'pago' AND entidad_id = ? AND valor_nuevo->>'estado' = 'REVERSADO'",
                        c.pago()))
                .isEqualTo(1);
        System.out.println("P-22 REVERSA | pago=" + c.pago() + " ACREDITADO -> " + estadoDelPago(c.pago())
                + " | cuota PAGADO -> " + estadoDe(c.obligacion()) + " | monto_pagado 500.00 -> "
                + pagadoDe(c.obligacion()));
    }

    @Test
    @DisplayName("la reversa dice QUIEN habia pagado y con que: lo pagado por QR no vuelve al saldo")
    void diceQuienPago() throws Exception {
        Caso c = pagado("500.00", 10);

        revertir(reverso(c.obligacion(), "500.00"));

        assertThat(cargaDelPacto("aporte_revertido", c.obligacion())
                        .path("usuarioId")
                        .asText())
                .isEqualTo(c.usuario().toString());
        assertThat(cargaDelPacto("aporte_revertido", c.obligacion())
                        .path("canal")
                        .asText())
                .isEqualTo("BILLETERA_MOVIL");

        UUID usuario = fixtura.usuario();
        UUID porQr = fixtura.obligacion(usuario, "500.00", 10).id();
        pagarPor("QR_INTEROPERABLE", porQr, contextoDe(usuario), "500.00");
        revertir(reverso(porQr, "500.00"));
        assertThat(cargaDelPacto("aporte_revertido", porQr).path("canal").asText())
                .isEqualTo("QR_INTEROPERABLE");
    }

    @Test
    @DisplayName(
            "limite · el MISMO evento dos veces revierte UNA vez (DUPLICADO), sin dejar la cuota con menos de cero")
    void eventoRepetido() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "500.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(revertir(r).resultado()).isEqualTo(Resultado.DUPLICADO);

        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.historial_estado_pago
                         WHERE pago_id = ? AND estado_nuevo = 'REVERSADO'
                        """,
                        c.pago()))
                .isEqualTo(1);
        System.out.println("P-22 IDEMPOTENCIA | mismo evento x2 -> REVERTIDO, DUPLICADO | monto_pagado="
                + pagadoDe(c.obligacion()) + " | filas REVERSADO del pago=1");
    }

    @Test
    @DisplayName("limite · la MISMA transaccion original en OTRO evento (el productor republica) no revierte dos veces")
    void mismaOriginalOtroEvento() {
        Caso c = pagado("500.00", 10);
        UUID original = UUID.randomUUID();

        assertThat(revertir(reversoDe(original, c.obligacion(), "500.00")).resultado())
                .isEqualTo(Resultado.REVERTIDO);
        assertThat(revertir(reversoDe(original, c.obligacion(), "500.00")).resultado())
                .isEqualTo(Resultado.YA_REVERTIDO);

        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(marcasDeLaOriginal(original)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · el MISMO dia del fin de gracia la cuota vuelve a PENDIENTE; un dia despues, a EN_MORA")
    void justoAlVencimiento() {
        Caso elDiaJusto = pagado("500.00", 0);
        Caso unDiaDespues = pagado("500.00", 0);
        var fin = finDeGraciaDe(elDiaJusto.obligacion());

        var justo = revertirCon(reverso(elDiaJusto.obligacion(), "500.00"), elDia(fin));
        var despues = revertirCon(reverso(unDiaDespues.obligacion(), "500.00"), elDia(fin.plusDays(1)));

        assertThat(justo.estadoDeLaObligacion()).contains("PENDIENTE");
        assertThat(estadoDe(elDiaJusto.obligacion())).isEqualTo("PENDIENTE");
        assertThat(despues.estadoDeLaObligacion()).contains("EN_MORA");
        assertThat(estadoDe(unDiaDespues.obligacion())).isEqualTo("EN_MORA");
    }

    @Test
    @DisplayName("limite · una cuota ya vencida vuelve a EN_MORA (no a PENDIENTE), para que corran los recargos")
    void vencidaVuelveAMora() {
        Caso c = pagado("500.00", -10);

        var salida = revertir(reverso(c.obligacion(), "500.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "limite · con dos pagos (Bs 200 y Bs 300) se revierte solo el del importe reversado: PAGADO_PARCIAL con"
                    + " Bs 200, igual a la suma de los pagos vigentes")
    void soloElPagoDelImporte() {
        UUID usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);
        ContextoSesion ctx = contextoDe(usuario);
        var primero = pagar(obligacion.id(), ctx, "200.00");
        var segundo = pagar(obligacion.id(), ctx, "300.00");

        var salida = revertir(reverso(obligacion.id(), "300.00"));

        assertThat(salida.pagoId()).contains(segundo.pagoId());
        assertThat(estadoDelPago(primero.pagoId())).isEqualTo("ACREDITADO");
        assertThat(estadoDelPago(segundo.pagoId())).isEqualTo("REVERSADO");
        assertThat(estadoDe(obligacion.id())).isEqualTo("PAGADO_PARCIAL");
        assertThat(pagosVigentes(obligacion.id())).isEqualByComparingTo("200.00");
        assertThat(pagadoDe(obligacion.id())).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName(
            "limite · dos pagos IGUALES (Bs 250 + Bs 250) y dos reversas: cada una toma un pago distinto; una tercera"
                    + " no encuentra pago y no deja la cuota en negativo")
    void pagosIgualesYUnaReversaDeMas() {
        UUID usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);
        ContextoSesion ctx = contextoDe(usuario);
        pagar(obligacion.id(), ctx, "250.00");
        pagar(obligacion.id(), ctx, "250.00");

        var una = revertir(reverso(obligacion.id(), "250.00"));
        assertThat(estadoDe(obligacion.id())).isEqualTo("PAGADO_PARCIAL");
        var otra = revertir(reverso(obligacion.id(), "250.00"));
        var deMas = revertir(reverso(obligacion.id(), "250.00"));

        assertThat(una.pagoId()).isNotEqualTo(otra.pagoId());
        assertThat(otra.estadoDeLaObligacion()).contains("PENDIENTE");
        assertThat(deMas.resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        assertThat(pagadoDe(obligacion.id())).isEqualByComparingTo("0.00");
        assertThat(pagosVigentes(obligacion.id())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("limite · concurrencia: dos eventos DISTINTOS de la misma original al mismo tiempo revierten UNA vez")
    void concurrencia() throws Exception {
        Caso c = pagado("500.00", 10);
        UUID original = UUID.randomUUID();

        var resultados = enParalelo(
                () -> revertir(reversoDe(original, c.obligacion(), "500.00")).resultado(),
                () -> revertir(reversoDe(original, c.obligacion(), "500.00")).resultado());

        assertThat(resultados).containsExactlyInAnyOrder(Resultado.REVERTIDO, Resultado.YA_REVERTIDO);
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
    }
}
