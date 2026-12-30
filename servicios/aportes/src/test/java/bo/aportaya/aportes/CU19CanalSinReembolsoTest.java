package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19AprobarReembolso;
import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.CanalesDeReembolso;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.DisputaPagoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

/** CU-19 · AP-CU19-20, con {@code svc_aportes}. Los pedidos «de antes» se hacen con el interruptor encendido. */
class CU19CanalSinReembolsoTest extends BaseDeAportes {

    private UUID duena;
    private UUID otra;

    @BeforeEach
    void personas() {
        duena = fixtura.usuario();
        otra = fixtura.usuario();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero cien() {
        return Dinero.de("100.00", Moneda.BOB);
    }

    private UUID pago(String canal) {
        var cuota = fixtura.obligacion(duena, "100.00", 10);
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                cuota.id(),
                                cien(),
                                Dinero.de("0.00", Moneda.BOB),
                                canal,
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(duena)))
                .pagoId();
    }

    private UUID pedir(CU19ReembolsarPago con, UUID pagoId) {
        var entrada = new EntradaReembolso(
                pagoId, cien(), "DUPLICADO", UUID.randomUUID().toString());
        return transaccion
                .execute(t -> con.solicitar(entrada, contextoDe(duena)))
                .reembolsoId();
    }

    private static CU19ReembolsarPago reembolsos(CanalesDeReembolso canales) {
        return new CU19ReembolsarPago(
                new Datos(dsl),
                new PagoRepositorio(),
                new DisputaPagoRepositorio(),
                new ObligacionRepositorio(),
                consumidos,
                new Outbox("aportes"),
                canales,
                Reloj.delSistema(),
                Duration.ofDays(7));
    }

    /** El pedido hecho cuando todavia se admitia. */
    private UUID pedidoDeAntes(UUID pagoId) {
        return pedir(reembolsos(Mockito.mock(CanalesDeReembolso.class)), pagoId);
    }

    private static CU19AprobarReembolso aprobacion(boolean otrosCanales) {
        var obligaciones = new ObligacionRepositorio();
        return new CU19AprobarReembolso(
                new Datos(dsl),
                new PagoRepositorio(),
                obligaciones,
                interesCU,
                new CanalesDeReembolso(otrosCanales),
                new Outbox("aportes"),
                new AuditoriaRepositorio(),
                new DevolucionDeUnPago(obligaciones, BaseDeCalendario.mora(Reloj.delSistema())),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
    }

    private static void rechaza(ThrowingCallable acto) {
        assertThatThrownBy(acto)
                .hasMessageContaining("Escribi a Soporte")
                .extracting("codigo")
                .hasToString("AP-CU19-20");
    }

    /** La cuota sigue pagada, el pago acreditado y ningun aviso le pide a nucleo-financiero mover plata. */
    private void nadaCambio(UUID pagoId) {
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.obligacion_aporte o JOIN aportes.pago p ON p.obligacion_id = o.id
                         WHERE p.id = ? AND o.estado = 'PAGADO' AND o.monto_pagado = 100.00 AND p.estado = 'ACREDITADO'
                        """,
                        pagoId))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.evento_dominio e JOIN aportes.reembolso r ON r.id = e.agregado_id
                         WHERE r.pago_id = ? AND e.tipo = 'aportes.reembolso_ejecutado'
                        """,
                        pagoId))
                .isZero();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"QR_INTEROPERABLE", "TRANSFERENCIA_BANCARIA", "TARJETA", "COMPENSACION_INTERNA"})
    @DisplayName(
            "Dada una cuota que no se pagó con la billetera · Cuando se pide o se aprueba su reembolso · Entonces se rechaza y la cuota sigue pagada")
    void otroCanal(String canal) {
        UUID pagoId = pago(canal);
        rechaza(() -> pedir(reembolsoCU, pagoId));
        assertThat(contar("SELECT count(*)::int FROM aportes.reembolso WHERE pago_id = ?", pagoId))
                .isZero();

        UUID deAntes = pedidoDeAntes(pagoId);
        rechaza(() -> aprobacionCU.aprobar(deAntes, contextoDe(otra)));
        nadaCambio(pagoId);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"TRANSFERENCIA_BANCARIA", "TARJETA", "COMPENSACION_INTERNA"})
    @DisplayName("rechaza, con los otros canales encendidos, lo que nucleo-financiero no sabe devolver")
    void encendidoSoloSumaElQr(String canal) {
        UUID pagoId = pago(canal);
        var cu19 = reembolsos(new CanalesDeReembolso(true));
        rechaza(() -> pedir(cu19, pagoId));
        assertThat(contar("SELECT count(*)::int FROM aportes.reembolso WHERE pago_id = ?", pagoId))
                .isZero();
        UUID deAntes = pedidoDeAntes(pagoId);
        rechaza(() -> aprobacion(true).aprobar(deAntes, contextoDe(otra)));
        nadaCambio(pagoId);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BILLETERA_MOVIL", "QR_INTEROPERABLE"})
    @DisplayName("cuadre: con los otros canales encendidos entran la billetera y el QR")
    void encendidoAdmite(String canal) {
        UUID uno = pedir(reembolsos(new CanalesDeReembolso(true)), pago(canal));
        assertThat(aprobacion(true).aprobar(uno, contextoDe(otra)).estado()).isEqualTo("APROBADO");
    }

    @Test
    @DisplayName("rechaza aprobar el pedido de antes, pero se puede rechazar o retirar, y la lista dice por qué")
    void deAntes() {
        UUID pagoId = pago("QR_INTEROPERABLE");
        UUID uno = pedidoDeAntes(pagoId);
        var pendientes = new ReembolsosPendientes(
                new Datos(dsl), new ReembolsosPendientesRepositorio(), new PagoRepositorio(), CANALES);
        var backoffice = bo.aportaya.plataforma.dominio.ContextoSesion.de(
                otra, "BACKOFFICE", contextoDe(otra).traza());
        assertThat(transaccion
                        .execute(t -> pendientes.listar(null, null, 100, backoffice))
                        .items())
                .filteredOn(f -> f.pendiente().reembolsoId().equals(uno))
                .singleElement()
                .satisfies(f -> assertThat(f.canalAdmitido()).isFalse());

        var rechazar = new CU19RechazarReembolso(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                new RechazoDeReembolsoRepositorio(),
                new AuditoriaRepositorio(),
                Reloj.delSistema(),
                interesCU,
                transaccion.getTransactionManager());
        rechazar.rechazar(uno, "Se resuelve por otra via con la persona.", true, contextoDe(otra));
        UUID dos = pedidoDeAntes(pagoId);
        rechazar.rechazar(dos, "Lo retiro, me lo resuelven por Soporte.", false, contextoDe(duena));
        nadaCambio(pagoId);
    }

    @Test
    @DisplayName(
            "reintento: lo pagado con la billetera se reembolsa como siempre, y repetir uno ya hecho contesta lo mismo")
    void billetera() {
        UUID deBilletera = pedir(reembolsoCU, pago("BILLETERA_MOVIL"));
        assertThat(aprobacionCU.aprobar(deBilletera, contextoDe(otra)).estado()).isEqualTo("APROBADO");

        // Con el interruptor encendido se hizo uno de otro canal; apagarlo despues no cambia lo que se le contesta.
        UUID hecho = pedidoDeAntes(pago("QR_INTEROPERABLE"));
        var primera = aprobacion(true).aprobar(hecho, contextoDe(otra));
        assertThat(aprobacionCU.aprobar(hecho, contextoDe(otra)).estado()).isEqualTo(primera.estado());
    }
}
