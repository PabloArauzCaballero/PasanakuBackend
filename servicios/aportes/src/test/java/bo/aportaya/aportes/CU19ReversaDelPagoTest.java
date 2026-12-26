package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoRechazado;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Condicion 172 · solo cuenta como devuelto lo que se devolvio. Los avisos de {@code nucleo-financiero} son dobles de sus pactos: que
 * un reverso y un reembolso del mismo pago no salgan los dos lo prueba {@code CU14UnaSolaDevolucionTest} en ese servicio.
 */
class CU19ReversaDelPagoTest extends BaseDeReversaDeAporte {

    private static final String AVISO = "aportes.reembolso_atendido_por_reversa";

    private UUID pedir(Caso c, String monto) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(c.pago(), bob(monto), "DUPLICADO", "c172-" + UUID.randomUUID()),
                        contextoDe(fixtura.usuario())))
                .reembolsoId();
    }

    private void aprobar(UUID reembolso) {
        var otro = contextoDe(fixtura.usuario());
        transaccion.execute(t -> aprobacionCU.aprobar(reembolso, otro));
    }

    private boolean elLibroNoLoHizo(Caso c, UUID reembolso) {
        var seguir = new CU19SeguirElCierre(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                new CierreDeAportesRepositorio(),
                consumidos,
                new AuditoriaRepositorio(),
                Reloj.delSistema());
        return Boolean.TRUE.equals(transaccion.execute(t -> seguir.rechazado(new ReembolsoRechazado(
                UUID.randomUUID(), UUID.randomUUID(), reembolso, c.pago(), "APORTE_YA_DEVUELTO"))));
    }

    private String estadoDelReembolso(UUID reembolso) {
        return new PagoRepositorio().verReembolso(dsl, reembolso).orElseThrow().estado();
    }

    private void quedoDevueltaUnaVez(Caso c, UUID... cerrados) {
        assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
        assertThat(pagadoDe(c.obligacion()))
                .isEqualByComparingTo("0.00")
                .isEqualByComparingTo(pagosVigentes(c.obligacion()));
        assertThat(eventos("aportes.aporte_revertido", c.obligacion())).isEqualTo(1);
        for (UUID reembolso : cerrados) {
            assertThat(contar(
                            "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? AND estado_nuevo = 'RECHAZADO' AND motivo IN ('Atendido por el reverso de la cuota', 'Esa plata ya se devolvio por otra via')",
                            reembolso))
                    .isEqualTo(1);
            assertThat(estadoDelReembolso(reembolso)).isEqualTo("RECHAZADO");
        }
    }

    @ParameterizedTest(name = "el aviso dice que pago es: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName(
            "Dado un pago con un reembolso pedido y sin aprobar · Cuando se reversa ese pago · Entonces la cuota queda pendiente, el pedido se cierra solo con su aviso y ya no se puede aprobar")
    void pedidoSinAprobar(boolean conPago) {
        Caso c = pagado("500.00", 10);
        UUID uno = pedir(c, "100.00");
        UUID otro = pedir(c, "400.00");
        var r = conPago ? reversoDelPago(c.pago(), c.obligacion(), "500.00") : reverso(c.obligacion(), "500.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(revertir(r).resultado()).isEqualTo(Resultado.DUPLICADO);

        quedoDevueltaUnaVez(c, uno, otro);
        assertThat(eventos(AVISO, uno)).isEqualTo(1);
        assertThat(eventos(AVISO, otro)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ? AND payload->>'usuarioId' = ?",
                        AVISO,
                        uno,
                        c.usuario().toString()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'reembolso' AND entidad_id = ? AND motivo = 'ATENDIDO_POR_LA_REVERSA'",
                        uno))
                .isEqualTo(1);
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> aprobar(uno))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-01");
        assertThat(eventos("aportes.reembolso_ejecutado", uno)).isZero();
    }

    @ParameterizedTest(name = "la reversa llega primero: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName(
            "Dado un reembolso aprobado que el libro no hizo porque gano la reversa · Cuando llegan los dos avisos en cualquier orden · Entonces la cuota queda pendiente y la plata volvio una sola vez")
    void aprobadoQueElLibroNoHizo(boolean primeroLaReversa) {
        for (String monto : new String[] {"500.00", "200.00"}) {
            Caso c = pagado("500.00", 10);
            UUID aprobado = pedir(c, monto);
            aprobar(aprobado);
            var r = reversoDelPago(c.pago(), c.obligacion(), "500.00");

            if (primeroLaReversa) {
                assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
                assertThat(elLibroNoLoHizo(c, aprobado)).isFalse();
            } else {
                assertThat(elLibroNoLoHizo(c, aprobado)).isTrue();
                assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
            }

            quedoDevueltaUnaVez(c, aprobado);
        }
    }

    @RepeatedTest(10)
    @DisplayName(
            "concurrencia · la aprobacion, la reversa y el aviso del libro a la vez: la cuota termina pendiente y el reembolso cerrado")
    void todoALaVez() throws Exception {
        Caso c = pagado("500.00", 10);
        UUID pedido = pedir(c, "200.00");
        var r = reversoDelPago(c.pago(), c.obligacion(), "500.00");

        var resultados = enParalelo(
                () -> {
                    var rechazo = org.assertj.core.api.Assertions.catchThrowable(() -> aprobar(pedido));
                    return rechazo == null
                            ? "APROBADO"
                            : ((ErrorDeNegocio) rechazo).codigo().toString();
                },
                () -> revertir(r).resultado().name());

        assertThat(resultados.get(1)).isEqualTo("REVERTIDO");
        assertThat(resultados.get(0)).isIn("APROBADO", "AP-CU19-01");
        elLibroNoLoHizo(c, pedido);
        quedoDevueltaUnaVez(c, pedido);
    }

    @Test
    @DisplayName(
            "Dada una cuota pagada en dos veces por el mismo importe · Cuando se reversa el primer pago · Entonces cambia ese y no el otro, y el reembolso del otro sigue en pie")
    void dosPagosIguales() {
        UUID usuario = fixtura.usuario();
        var cuota = fixtura.obligacion(usuario, "500.00", 10);
        var ctx = contextoDe(usuario);
        UUID primero = pagar(cuota.id(), ctx, "250.00").pagoId();
        UUID segundo = pagar(cuota.id(), ctx, "250.00").pagoId();
        UUID delSegundo = pedir(new Caso(usuario, cuota.id(), segundo, ctx), "250.00");

        assertThat(revertir(reversoDelPago(primero, cuota.id(), "250.00")).pagoId())
                .contains(primero);

        assertThat(estadoDelPago(primero)).isEqualTo("REVERSADO");
        assertThat(estadoDelPago(segundo)).isEqualTo("ACREDITADO");
        assertThat(estadoDelReembolso(delSegundo)).isEqualTo("SOLICITADO");
        assertThat(pagadoDe(cuota.id())).isEqualByComparingTo("250.00");
        assertThat(revertir(reversoDelPago(primero, cuota.id(), "250.00")).resultado())
                .isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);
        assertThat(estadoDelPago(segundo)).isEqualTo("ACREDITADO");
    }

    @ParameterizedTest(name = "con un reembolso aprobado que el libro no hizo: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName(
            "Dada una cuota de quien ya se fue del grupo · Cuando se reversa su pago · Entonces queda anulada y no se le vuelve a cobrar")
    void deQuienYaSeFue(boolean conReembolso) {
        Caso c = pagado("500.00", 10);
        UUID participante = (UUID) dslFixtura.fetchValue(
                "SELECT participante_id FROM aportes.obligacion_aporte WHERE id = ?", c.obligacion());
        transaccion.execute(t -> BaseDeCalendario.retirados(Reloj.delSistema())
                .procesar(new bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado.ParticipanteRetirado(
                        UUID.randomUUID(), UUID.randomUUID(), participante, java.time.Instant.now())));
        if (conReembolso) {
            aprobar(pedir(c, "500.00"));
        }

        assertThat(revertir(reversoDelPago(c.pago(), c.obligacion(), "500.00")).resultado())
                .isEqualTo(Resultado.REVERTIDO);

        assertThat(estadoDe(c.obligacion())).isEqualTo("ANULADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un reembolso hecho por error · Cuando se reversa el reembolso · Entonces la cuota vuelve a figurar pagada, una sola vez, y se puede devolver de nuevo")
    void seReversaElReembolso() {
        Caso c = pagado("500.00", 10);
        UUID reembolso = pedir(c, "200.00");
        aprobar(reembolso);
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("300.00");
        var r = reverso(reembolso, "200.00");

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REEMBOLSO_DESHECHO);
        assertThat(revertir(new TransaccionReversada(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                r.transaccionOriginalId(),
                                r.origenTipo(),
                                r.origenId(),
                                r.monto(),
                                r.pagoId()))
                        .resultado())
                .isEqualTo(Resultado.REEMBOLSO_DESHECHO);

        assertThat(estadoDelReembolso(reembolso)).isEqualTo("RECHAZADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        aprobar(pedir(c, "500.00"));
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "fuera de orden · se reversaron el reembolso y despues el pago, y los avisos llegan al reves: sin caso falso para operaciones")
    void losDosReversosAlReves() {
        Caso c = pagado("500.00", 10);
        UUID reembolso = pedir(c, "500.00");
        aprobar(reembolso);
        revertir(reversoDelPago(c.pago(), c.obligacion(), "500.00"));
        var delReembolso = reverso(reembolso, "500.00");

        assertThat(revertir(delReembolso).resultado()).isEqualTo(Resultado.REEMBOLSO_DESHECHO);

        quedoDevueltaUnaVez(c, reembolso);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'transaccion_reversada' AND entidad_id = ?",
                        delReembolso.transaccionOriginalId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · el reverso de un reverso, de un libro de antes: la cuota no cambia y queda una fila para operaciones")
    void reversoDeUnReverso() {
        Caso c = pagado("500.00", 10);
        var r = reversoDelPago(c.pago(), c.obligacion(), "500.00");
        revertir(r);
        var deshecho = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "AJUSTE",
                r.transaccionOriginalId(),
                bob("500.00"),
                java.util.Optional.empty());

        assertThat(revertir(deshecho).resultado()).isEqualTo(Resultado.REVERSO_DE_UN_REVERSO);

        quedoDevueltaUnaVez(c);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'transaccion_reversada' AND entidad_id = ? AND valor_nuevo->>'resultado' = 'REVERSO_DE_UN_REVERSO'",
                        deshecho.transaccionOriginalId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · quien aprobo un reembolso que cerro la reversa y lo reintenta no vuelve a ver que se ejecuto")
    void quienAproboYReintenta() {
        Caso c = pagado("500.00", 10);
        UUID reembolso = pedir(c, "200.00");
        var aprueba = contextoDe(fixtura.usuario());
        transaccion.execute(t -> aprobacionCU.aprobar(reembolso, aprueba));
        assertThat(transaccion
                        .execute(t -> aprobacionCU.aprobar(reembolso, aprueba))
                        .estado())
                .isEqualTo("EJECUTADO");
        revertir(reversoDelPago(c.pago(), c.obligacion(), "500.00"));

        assertThat(catchThrowableOfType(
                                ErrorDeNegocio.class,
                                () -> transaccion.execute(t -> aprobacionCU.aprobar(reembolso, aprueba)))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-01");
    }
}
