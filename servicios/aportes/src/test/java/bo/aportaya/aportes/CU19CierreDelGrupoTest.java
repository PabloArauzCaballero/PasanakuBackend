package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.AporteCerrado;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoRechazado;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-BIL-51 del lado de {@code aportes}. Los avisos de {@code nucleo-financiero} son dobles de sus pactos. */
class CU19CierreDelGrupoTest extends BaseDeAportes {

    private CU19SeguirElCierre seguir;

    @BeforeEach
    void preparar() {
        seguir = new CU19SeguirElCierre(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                new CierreDeAportesRepositorio(),
                consumidos,
                new AuditoriaRepositorio(),
                Reloj.delSistema());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID obligacion, UUID pago) {}

    private Caso pagada() {
        UUID usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, "500.00", 10);
        var cobro = transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "cob-" + UUID.randomUUID(),
                        obligacion.id(),
                        bob("500.00"),
                        bob("0.00"),
                        "BILLETERA_MOVIL",
                        "ref-" + UUID.randomUUID(),
                        Optional.empty(),
                        true),
                contextoDe(usuario)));
        return new Caso(obligacion.id(), cobro.pagoId());
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID pedir(Caso c, String monto) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(c.pago(), bob(monto), "DUPLICADO", "r-" + UUID.randomUUID()),
                        contextoDe(fixtura.usuario())))
                .reembolsoId();
    }

    private void aprobar(UUID reembolso) {
        UUID otro = fixtura.usuario();
        transaccion.execute(t -> aprobacionCU.aprobar(reembolso, contextoDe(otro)));
    }

    private int cerrar(Caso c) {
        return transaccion.execute(t -> seguir.cerrado(new AporteCerrado(UUID.randomUUID(), c.pago())));
    }

    private boolean rechazar(ReembolsoRechazado aviso) {
        return Boolean.TRUE.equals(transaccion.execute(t -> seguir.rechazado(aviso)));
    }

    private static String cuota(Caso c) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT estado || '/' || monto_pagado FROM aportes.obligacion_aporte WHERE id = ?", c.obligacion()));
    }

    private static String estado(UUID reembolso) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT estado_nuevo FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? ORDER BY fecha_hora DESC LIMIT 1",
                reembolso));
    }

    @Test
    @DisplayName(
            "Dada una cuota que se devolvió al terminar el grupo · Cuando se pide o se aprueba su reembolso · Entonces se rechaza, y el que estaba pedido queda RECHAZADO")
    void cerrada() {
        Caso c = pagada();
        UUID pedido = pedir(c, "200.00");

        assertThat(cerrar(c)).isEqualTo(1);
        assertThat(cerrar(c)).isZero();

        assertThat(estado(pedido)).isEqualTo("RECHAZADO");
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> aprobar(pedido))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-07");
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(c, "100.00"))
                        .codigo()
                        .toString())
                .isEqualTo("AP-CU19-07");
        assertThat(cuota(c)).isEqualTo("PAGADO/500.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_ejecutado'"))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un reembolso aprobado que el libro no hizo · Cuando llega su rechazo · Entonces queda RECHAZADO y la cuota recupera lo pagado, una sola vez")
    void elLibroNoLoHizo() {
        Caso c = pagada();
        UUID reembolso = pedir(c, "200.00");
        aprobar(reembolso);
        assertThat(cuota(c)).isEqualTo("PAGADO_PARCIAL/300.00");
        var aviso =
                new ReembolsoRechazado(UUID.randomUUID(), UUID.randomUUID(), reembolso, c.pago(), "APORTE_YA_DEVUELTO");

        assertThat(rechazar(aviso)).isTrue();
        assertThat(rechazar(aviso)).isFalse();
        var conOtroSobre =
                new ReembolsoRechazado(UUID.randomUUID(), UUID.randomUUID(), reembolso, c.pago(), "APORTE_YA_DEVUELTO");
        assertThat(rechazar(conOtroSobre)).isFalse();

        assertThat(estado(reembolso)).isEqualTo("RECHAZADO");
        assertThat(cuota(c)).isEqualTo("PAGADO/500.00");
    }

    @Test
    @DisplayName(
            "Dada una cuota de quien ya se fue del grupo · Cuando se le reembolsa, entera o en parte · Entonces no se le vuelve a cobrar, y si el libro no hizo el reembolso queda como estaba")
    void deQuienYaSeFue() {
        for (var caso : new String[][] {{"500.00", "ANULADO/0.00"}, {"200.00", "PAGADO/300.00"}}) {
            Caso c = pagada();
            seFue(c);
            UUID reembolso = pedir(c, caso[0]);
            aprobar(reembolso);
            assertThat(cuota(c)).isEqualTo(caso[1]);

            assertThat(rechazar(new ReembolsoRechazado(
                            UUID.randomUUID(), UUID.randomUUID(), reembolso, c.pago(), "APORTE_YA_DEVUELTO")))
                    .isTrue();
            assertThat(cuota(c)).isEqualTo("PAGADO/500.00");
            assertThat(contar(
                            "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE id = ? AND monto_esperado = 500.00",
                            c.obligacion()))
                    .isEqualTo(1);
        }
    }

    private static String porQue(UUID reembolso) {
        return String.valueOf(dslFixtura.fetchValue(
                "SELECT motivo FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? ORDER BY fecha_hora DESC LIMIT 1",
                reembolso));
    }

    @Test
    @DisplayName(
            "compensa: un rechazo del libro por restitucion dice que la devolucion esta pendiente, no que se devolvio")
    void elLibroRechazaPorRestitucion() {
        Caso c = pagada();
        UUID reembolso = pedir(c, "200.00");
        aprobar(reembolso);

        assertThat(rechazar(new ReembolsoRechazado(
                        UUID.randomUUID(), UUID.randomUUID(), reembolso, c.pago(), "APORTE_EN_RESTITUCION")))
                .isTrue();

        assertThat(porQue(reembolso)).isEqualTo("La devolucion de esa cuota esta pendiente: todavia no se pago");
        assertThat(cuota(c)).isEqualTo("PAGADO/500.00");
    }

    @Test
    @DisplayName("rechaza: cerrada con la devolucion pendiente, ni lo pedido ni lo nuevo dicen que ya se devolvio")
    void cerradaEnRestitucion() {
        Caso c = pagada();
        UUID pedido = pedir(c, "200.00");

        int cerrados = transaccion.execute(
                t -> seguir.cerrado(new AporteCerrado(UUID.randomUUID(), c.pago(), "APORTE_EN_RESTITUCION")));
        assertThat(cerrados).isEqualTo(1);

        assertThat(porQue(pedido)).isEqualTo("La devolucion de esa cuota esta pendiente: todavia no se pago");
        var rechazo = catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(c, "100.00"));
        assertThat(rechazo.codigo().toString()).isEqualTo("AP-CU19-07");
        assertThat(rechazo).hasMessageContaining("todavia no se pago");
    }

    private void seFue(Caso c) {
        UUID participante = (UUID) dslFixtura.fetchValue(
                "SELECT participante_id FROM aportes.obligacion_aporte WHERE id = ?", c.obligacion());
        transaccion.execute(t -> BaseDeCalendario.retirados(Reloj.delSistema())
                .procesar(new bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado.ParticipanteRetirado(
                        UUID.randomUUID(), UUID.randomUUID(), participante, java.time.Instant.now())));
    }
}
